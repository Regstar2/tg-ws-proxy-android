package main

import (
	"testing"
	"time"
)

type workerRefillTestDial func(WorkerPoolKey) (*RawWebSocket, error)

func (f workerRefillTestDial) DialWorker(key WorkerPoolKey) (*RawWebSocket, error) {
	return f(key)
}

func TestWorkerPoolWarmupDoesNotDialPausedDomains(t *testing.T) {
	withWorkerWsPreconnect(t, true)
	withPoolSize(t, 1)
	resetWorkerCircuitForTests()
	t.Cleanup(resetWorkerCircuitForTests)
	now := time.Date(2026, 12, 19, 17, 0, 0, 0, time.UTC)
	domains := []string{"quota.invalid", "temporary.invalid"}
	markWorkerQuotaExhausted(domains[0], now.Add(time.Hour))
	markWorkerTemporaryFailure(domains[1], now)
	attempts := make(chan WorkerPoolKey, 32)
	pool := newWorkerWsPool(workerRefillTestDial(func(key WorkerPoolKey) (*RawWebSocket, error) {
		attempts <- key
		return newFakeWebSocket(), nil
	}))
	pool.circuitNow = func() time.Time { return now }
	pool.now = func() float64 { return 1 }
	t.Cleanup(pool.CloseAll)
	settings := runtimeSettings{Worker: workerConfig{Enabled: true, Domain: domains[0]}}
	if len(workerWarmupKeys(settings, domains)) == 0 {
		t.Fatal("fixture did not produce warmup keys")
	}

	pool.Warmup(settings, domains)
	waitWorkerPoolRefills(t, pool)
	now = now.Add(45*time.Second - time.Nanosecond)
	pool.maintainOnce(settings, domains)
	waitWorkerPoolRefills(t, pool)
	if got := len(attempts); got != 0 {
		t.Fatalf("warmup made %d dial(s) while all domains were paused", got)
	}

	now = now.Add(time.Nanosecond)
	pool.maintainOnce(settings, domains)
	waitWorkerPoolRefills(t, pool)
	if len(attempts) == 0 {
		t.Fatal("maintenance did not refill the worker whose pause expired")
	}
	refilled := make(map[WorkerPoolKey]bool)
	for len(attempts) != 0 {
		key := <-attempts
		if key.WorkerDomain != domains[1] || refilled[key] {
			t.Fatalf("unexpected or repeated refill at first expiry: %+v", key)
		}
		refilled[key] = true
	}
}

func TestWorkerPoolPausedDomainDoesNotStartClientRefill(t *testing.T) {
	for _, get := range []struct {
		name string
		warm bool
		do   func(*WorkerWsPool, WorkerPoolKey) *RawWebSocket
	}{
		{"Get miss", false, (*WorkerWsPool).Get},
		{"Get hit", true, (*WorkerWsPool).Get},
		{"GetForSession hit", true, (*WorkerWsPool).GetForSession},
	} {
		t.Run(get.name, func(t *testing.T) {
			withWorkerWsPreconnect(t, true)
			withPoolSize(t, 1)
			resetWorkerCircuitForTests()
			t.Cleanup(resetWorkerCircuitForTests)
			dialer := &fakeWorkerDialer{}
			pool := newWorkerWsPool(dialer)
			t.Cleanup(pool.CloseAll)
			key := testWorkerKey()
			socket := newFakeWebSocket()
			defer socket.Close()
			if get.warm {
				pool.idle[key] = []poolEntry{{ws: socket, created: pool.now()}}
			}
			markWorkerQuotaExhausted(key.WorkerDomain, time.Now().Add(time.Hour))

			got := get.do(pool, key)
			waitWorkerPoolRefills(t, pool)
			if (get.warm && got != socket) || (!get.warm && got != nil) {
				t.Fatal("checkout changed existing foreground cache behavior")
			}
			if n := dialer.count.Load(); n != 0 {
				t.Fatalf("client pool access started %d dial(s) while domain was paused", n)
			}
		})
	}
}

func TestWorkerPoolCloseAllRejectsInFlightRefill(t *testing.T) {
	withWorkerWsPreconnect(t, true)
	withPoolSize(t, 1)
	started := make(chan struct{})
	release := make(chan struct{})
	socket := newFakeWebSocket()
	dialer := workerRefillTestDial(func(WorkerPoolKey) (*RawWebSocket, error) {
		close(started)
		<-release
		return socket, nil
	})
	pool := newWorkerWsPool(dialer)
	t.Cleanup(pool.CloseAll)
	defer func() {
		select {
		case <-release:
		default:
			close(release)
		}
	}()
	key := testWorkerKey()
	if got := pool.Get(key); got != nil {
		t.Fatal("empty pool must miss")
	}
	select {
	case <-started:
	case <-time.After(time.Second):
		t.Fatal("refill did not start")
	}
	pool.CloseAll()
	close(release)

	deadline := time.Now().Add(2 * time.Second)
	for !socket.closed.Load() && pool.IdleCount() == 0 && time.Now().Before(deadline) {
		time.Sleep(time.Millisecond)
	}
	if got := pool.IdleCount(); got != 0 || !socket.closed.Load() {
		t.Fatalf("late refill after CloseAll: idle=%d, socket closed=%t", got, socket.closed.Load())
	}
}
