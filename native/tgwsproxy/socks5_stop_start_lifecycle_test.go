package main

import (
	"bytes"
	"context"
	"errors"
	"io"
	"net"
	"sync/atomic"
	"testing"
	"testing/synctest"
	"time"
)

// The local client has completed negotiation and is holding its connection
// open without requesting any destination. Stop must actively close it and
// finish this listener's cleanup; waiting for the normal read deadline leaves
// a previous generation alive when Android issues an immediate new Start.
func TestRunProxyStopClosesPendingLocalClient(t *testing.T) {
	if logInfo == nil || logDebug == nil {
		initLogging(false)
	}
	runtimeCfgMu.Lock()
	previous := runtimeCfg
	runtimeCfg = runtimeSettings{Mode: modeCFOnly}
	runtimeCfgMu.Unlock()
	defer func() {
		runtimeCfgMu.Lock()
		runtimeCfg = previous
		runtimeCfgMu.Unlock()
	}()

	reservation, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	port := reservation.Addr().(*net.TCPAddr).Port
	addr := reservation.Addr().String()
	if err := reservation.Close(); err != nil {
		t.Fatal(err)
	}

	ctx, cancel := context.WithCancel(context.Background())
	started := make(chan error, 1)
	done := make(chan error, 1)
	go func() { done <- runProxy(ctx, "127.0.0.1", port, nil, started) }()
	var client net.Conn
	var joined bool
	defer func() {
		cancel()
		if client != nil {
			_ = client.Close()
		}
		if !joined {
			select {
			case <-done:
			case <-time.After(4 * time.Second):
				t.Error("test cleanup: proxy did not exit after local peer was closed")
			}
		}
	}()

	select {
	case err := <-started:
		if err != nil {
			t.Fatal(err)
		}
	case <-time.After(3 * time.Second):
		t.Fatal("proxy did not report bind")
	}
	client, err = net.DialTimeout("tcp", addr, time.Second)
	if err != nil {
		t.Fatal(err)
	}
	if err := client.SetDeadline(time.Now().Add(time.Second)); err != nil {
		t.Fatal(err)
	}
	if _, err := client.Write([]byte{5, 1, 0}); err != nil {
		t.Fatal(err)
	}
	reply := make([]byte, 2)
	if _, err := io.ReadFull(client, reply); err != nil || !bytes.Equal(reply, []byte{5, 0}) {
		t.Fatalf("local proxy greeting: reply=%v err=%v", reply, err)
	}

	cancel()
	if err := client.SetReadDeadline(time.Now().Add(time.Second)); err != nil {
		t.Fatal(err)
	}
	n, err := client.Read(make([]byte, 1))
	var timeout net.Error
	if n != 0 || err == nil || (errors.As(err, &timeout) && timeout.Timeout()) {
		t.Fatalf("Stop left a pending local client open: read=%d error=%v", n, err)
	}
	select {
	case err := <-done:
		joined = true
		if err != nil {
			t.Fatal(err)
		}
	case <-time.After(time.Second):
		t.Fatal("proxy stopped accepting but did not finish its shutdown")
	}
}

func TestSocks5NativeStopThenStartSamePort(t *testing.T) {
	const host = "127.0.0.1"
	// No destination is requested; the explicit mode also suppresses warmup.
	const config = "@connection_mode=cf_only,@worker_enabled=false"
	previousSettings := getRuntimeSettings()
	defer func() {
		_ = StopProxy()
		setRuntimeSettings(previousSettings)
	}()
	reserved, err := net.Listen("tcp", net.JoinHostPort(host, "0"))
	if err != nil {
		t.Fatal(err)
	}
	port := reserved.Addr().(*net.TCPAddr).Port
	addr := reserved.Addr().String()
	if err := reserved.Close(); err != nil {
		t.Fatal(err)
	}
	for i := 0; i < 2; i++ {
		if code := startSocks5Proxy(host, port, config, false); code != 0 {
			t.Fatalf("Start %d returned %d", i, code)
		}
		if code := startSocks5Proxy(host, port, config, false); code != -1 {
			t.Fatalf("additional Start returned %d; a live run must remain the only owner", code)
		}
		var client net.Conn
		func() {
			client, err = net.DialTimeout("tcp", addr, time.Second)
			if err != nil {
				t.Fatal(err)
			}
			defer client.Close()
			if err := client.SetDeadline(time.Now().Add(time.Second)); err != nil {
				t.Fatal(err)
			}
			if _, err := client.Write([]byte{5, 1, 0}); err != nil {
				t.Fatal(err)
			}
			reply := make([]byte, 2)
			if _, err := io.ReadFull(client, reply); err != nil || !bytes.Equal(reply, []byte{5, 0}) {
				t.Fatalf("generation %d greeting: reply=%v err=%v", i, reply, err)
			}
			if code := int(StopProxy()); code != 0 {
				t.Fatalf("Stop %d returned %d", i, code)
			}
			if err := client.SetReadDeadline(time.Now().Add(time.Second)); err != nil {
				t.Fatal(err)
			}
			_, err := client.Read(make([]byte, 1))
			var timeout net.Error
			if err == nil || (errors.As(err, &timeout) && timeout.Timeout()) {
				t.Fatalf("generation %d still has a client after Stop: %v", i, err)
			}
		}()
	}
}

func TestSocks5LifecycleWaitsForCleanupUnlessSuperseded(t *testing.T) {
	for _, tc := range []struct {
		name       string
		secondStop bool
		wantStart  int
	}{
		{name: "start after old cleanup", wantStart: 0},
		{name: "explicit second stop cancels pending start", secondStop: true, wantStart: -1},
	} {
		t.Run(tc.name, func(t *testing.T) {
			synctest.Test(t, func(t *testing.T) {
				var life socks5Lifecycle
				cancelled, release := make(chan struct{}), make(chan struct{})
				var cleaned atomic.Bool
				first := func() (socks5Serve, int) {
					return func(ctx context.Context, bind chan<- error) {
						bind <- nil
						<-ctx.Done()
						close(cancelled)
						<-release
					}, 0
				}
				if got := life.start(first, func() { cleaned.Store(true) }); got != 0 {
					t.Fatalf("first start returned %d", got)
				}
				stopped := make(chan int, 1)
				go func() { stopped <- life.stop() }()
				<-cancelled
				if life.isRunning() {
					t.Error("stopping runtime was still reported running")
				}

				next := make(chan int, 1)
				var prepared atomic.Bool
				go func() {
					next <- life.start(func() (socks5Serve, int) {
						prepared.Store(true)
						if !cleaned.Load() {
							t.Error("new runtime configured before old cleanup")
						}
						return func(ctx context.Context, bind chan<- error) {
							bind <- nil
							<-ctx.Done()
						}, 0
					}, func() {})
				}()
				synctest.Wait()
				if prepared.Load() || len(next) != 0 {
					t.Error("new runtime did not wait for cleanup")
				}

				stoppedAgain := make(chan int, 1)
				if tc.secondStop {
					go func() { stoppedAgain <- life.stop() }()
					synctest.Wait()
				}
				close(release)
				if got := <-stopped; got != 0 {
					t.Errorf("initial Stop returned %d", got)
				}
				if tc.secondStop {
					if got := <-stoppedAgain; got != 0 {
						t.Errorf("second Stop returned %d", got)
					}
				}
				if got := <-next; got != tc.wantStart {
					t.Errorf("pending Start returned %d; want %d", got, tc.wantStart)
				}
				if prepared.Load() == tc.secondStop {
					t.Error("stale pending start prepared a runtime, or fresh start was lost")
				}
				if life.isRunning() {
					if life.stop() != 0 {
						t.Error("replacement did not stay owned until its own stop")
					}
				} else if !tc.secondStop {
					t.Error("fresh replacement was not reported running")
				}
			})
		})
	}
}
