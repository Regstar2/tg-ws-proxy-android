package main

import (
	"context"
	"sync"
	"time"
)

const socks5LifecycleWait = 3 * time.Second

type socks5Serve func(context.Context, chan<- error)

type socks5Run struct {
	cancel   context.CancelFunc
	done     chan struct{}
	started  bool
	stopping bool
}

// Native SOCKS5 configuration and cleanup touch shared state. Keep the current
// run as its owner until cleanup completes, even after a command times out.
type socks5Lifecycle struct {
	mu        sync.Mutex
	current   *socks5Run
	stopEpoch uint64
}

func (l *socks5Lifecycle) start(prepare func() (socks5Serve, int), cleanup func()) int {
	l.mu.Lock()
	defer l.mu.Unlock()

	if old := l.current; old != nil {
		if !old.stopping {
			return -1
		}
		epoch := l.stopEpoch
		l.mu.Unlock()
		drained := waitForSocks5Run(old.done)
		l.mu.Lock()
		// An explicit Stop supersedes this pending Start even if the old run
		// drained during the wait. Concurrent Starts still have one owner.
		if !drained || l.stopEpoch != epoch || l.current != nil {
			return -1
		}
	}

	serve, code := prepare()
	if code != 0 {
		return code
	}
	ctx, cancel := context.WithCancel(context.Background())
	run := &socks5Run{cancel: cancel, done: make(chan struct{})}
	l.current = run
	started := make(chan error, 1)
	go func() {
		serve(ctx, started)
		l.mu.Lock()
		defer l.mu.Unlock()
		if run.started {
			cleanup()
		}
		l.current = nil
		close(run.done)
	}()
	if err := <-started; err != nil {
		run.stopping = true
		cancel()
		return -3
	}
	run.started = true
	return 0
}

func (l *socks5Lifecycle) stop() int {
	l.mu.Lock()
	l.stopEpoch++
	run := l.current
	if run == nil {
		l.mu.Unlock()
		return -1
	}
	run.stopping = true
	run.cancel()
	l.mu.Unlock()
	if !waitForSocks5Run(run.done) {
		return -1
	}
	return 0
}

func (l *socks5Lifecycle) isRunning() bool {
	l.mu.Lock()
	defer l.mu.Unlock()
	return l.current != nil && l.current.started && !l.current.stopping
}

func waitForSocks5Run(done <-chan struct{}) bool {
	timer := time.NewTimer(socks5LifecycleWait)
	defer timer.Stop()
	select {
	case <-done:
		return true
	case <-timer.C:
		return false
	}
}
