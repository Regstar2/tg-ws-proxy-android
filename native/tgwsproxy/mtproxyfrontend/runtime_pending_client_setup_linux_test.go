package mtproxyfrontend

import (
	"bytes"
	"context"
	"errors"
	"fmt"
	"io"
	"net"
	"syscall"
	"testing"
	"time"
)

type pendingClientSetupFixture struct {
	started chan context.Context
	release chan struct{}
	next    OutboundConnector
}

func (f *pendingClientSetupFixture) Capability() OutboundCapability {
	return OutboundCapability{Status: "READY", SelectedBackend: "direct_tcp"}
}

func (f *pendingClientSetupFixture) Connect(ctx context.Context, req OutboundRequest) (net.Conn, OutboundResult) {
	f.started <- ctx
	select {
	case <-ctx.Done():
		return nil, OutboundResult{Reason: "cancelled", Err: ctx.Err()}
	case <-f.release:
		return f.next.Connect(ctx, req)
	}
}

func startPendingClientSetupFixture(t *testing.T, next OutboundConnector) (*Runtime, string, *pendingClientSetupFixture) {
	t.Helper()
	pending := &pendingClientSetupFixture{started: make(chan context.Context, 2), release: make(chan struct{}), next: next}
	runtime := NewRuntime(nil, pending)
	port := reservePort(t)
	if result := runtime.Start(Config{Host: "127.0.0.1", Port: port, Secret: testSecret}); result.Err != nil {
		t.Fatalf("start frontend: %v", result.Err)
	}
	t.Cleanup(func() { _ = runtime.Stop() })
	return runtime, fmt.Sprintf("127.0.0.1:%d", port), pending
}

func openPendingClientSetup(t *testing.T, address string, started <-chan context.Context, payload []byte) (*net.TCPConn, context.Context) {
	t.Helper()
	peer, err := net.DialTimeout("tcp", address, 2*time.Second)
	if err != nil {
		t.Fatalf("open loopback client: %v", err)
	}
	t.Cleanup(func() { _ = peer.Close() })
	if err := peer.SetWriteDeadline(time.Now().Add(2 * time.Second)); err != nil {
		t.Fatalf("bound test client write: %v", err)
	}
	conn := peer.(*net.TCPConn)
	wire, encode, _ := buildClientHandshake(t, testSecret, protoPaddedIntermediate, 2)
	if err := writeFull(conn, wire); err != nil {
		t.Fatalf("send existing fixture handshake: %v", err)
	}
	select {
	case attempt := <-started:
		if len(payload) != 0 {
			if err := writeFull(conn, xorCopy(encode, payload)); err != nil {
				t.Fatalf("send pending fixture payload: %v", err)
			}
		}
		return conn, attempt
	case <-time.After(2 * time.Second):
		t.Fatal("frontend never entered pending outbound setup")
		return nil, nil
	}
}

func TestPendingClientAbortOnlyCancelsItsOwnSetup(t *testing.T) {
	runtime, address, pending := startPendingClientSetupFixture(t, fakeOutboundConnector{})
	aborted, attempt := openPendingClientSetup(t, address, pending.started, nil)
	_, healthy := openPendingClientSetup(t, address, pending.started, nil)
	if err := aborted.SetLinger(0); err != nil {
		t.Fatalf("enable abortive close on fixture: %v", err)
	}
	if err := aborted.Close(); err != nil {
		t.Fatalf("abort fixture client: %v", err)
	}
	select {
	case <-attempt.Done():
		if !errors.Is(context.Cause(attempt), syscall.ECONNRESET) {
			t.Fatalf("pending attempt lost the terminal socket cause: %v", context.Cause(attempt))
		}
	case <-time.After(time.Second):
		t.Fatal("aborted local TCP client did not cancel its pending outbound setup")
	}
	if err := healthy.Err(); err != nil {
		t.Fatalf("parallel healthy setup was cancelled: %v", err)
	}
	deadline := time.Now().Add(time.Second)
	for runtime.Status().ActiveConnections != 1 && time.Now().Before(deadline) {
		time.Sleep(5 * time.Millisecond)
	}
	status := runtime.Status()
	if status.ActiveConnections != 1 || status.LastError != "" {
		t.Fatalf("local abort changed shared runtime or routing failure: %+v", status)
	}
}

func TestPendingClientWriteHalfCloseKeepsDataAndSetup(t *testing.T) {
	payload := []byte("application payload buffered before outbound connect")
	upstream := &integrationOutboundConnector{
		clientPayloadLength: len(payload),
		received:            make(chan []byte, 1),
		errors:              make(chan error, 1),
		release:             make(chan struct{}),
	}
	t.Cleanup(func() { close(upstream.release) })
	_, address, pending := startPendingClientSetupFixture(t, upstream)
	client, attempt := openPendingClientSetup(t, address, pending.started, payload)
	if err := client.CloseWrite(); err != nil {
		t.Fatalf("half-close fixture client: %v", err)
	}
	select {
	case <-attempt.Done():
		t.Fatalf("graceful write-half-close cancelled setup: %v", context.Cause(attempt))
	case <-time.After(300 * time.Millisecond):
	}
	close(pending.release)
	select {
	case got := <-upstream.received:
		if !bytes.Equal(got, payload) {
			t.Fatalf("buffered payload was not forwarded intact: got %d bytes, want %d", len(got), len(payload))
		}
	case err := <-upstream.errors:
		t.Fatalf("local upstream fixture: %v", err)
	case <-time.After(2 * time.Second):
		t.Fatal("pending buffered payload never reached the local upstream fixture")
	}
}

type latePendingClientSetupFixture struct {
	started chan context.Context
	result  net.Conn
}

func (f *latePendingClientSetupFixture) Capability() OutboundCapability {
	return OutboundCapability{Status: "READY", SelectedBackend: "direct_tcp"}
}

func (f *latePendingClientSetupFixture) Connect(ctx context.Context, _ OutboundRequest) (net.Conn, OutboundResult) {
	f.started <- ctx
	<-ctx.Done()
	// A dial may actually complete as cancellation arrives. A late success
	// must be closed without becoming the confirmed route for other clients.
	return f.result, OutboundResult{ActualBackend: "direct_tcp", SelectedBackend: "direct_tcp", Reason: "connected"}
}

func TestPendingClientAbortClosesLateOutbound(t *testing.T) {
	outbound, upstream := net.Pipe()
	t.Cleanup(func() { _ = outbound.Close(); _ = upstream.Close() })
	fixture := &latePendingClientSetupFixture{started: make(chan context.Context, 1), result: outbound}
	runtime := NewRuntime(nil, fixture)
	port := reservePort(t)
	if result := runtime.Start(Config{Host: "127.0.0.1", Port: port, Secret: testSecret}); result.Err != nil {
		t.Fatalf("start frontend: %v", result.Err)
	}
	t.Cleanup(func() { _ = runtime.Stop() })
	client, _ := openPendingClientSetup(t, fmt.Sprintf("127.0.0.1:%d", port), fixture.started, nil)
	if err := client.SetLinger(0); err != nil {
		t.Fatalf("enable abortive close on fixture: %v", err)
	}
	if err := client.Close(); err != nil {
		t.Fatalf("abort fixture client: %v", err)
	}
	if err := upstream.SetReadDeadline(time.Now().Add(time.Second)); err != nil {
		t.Fatalf("bound test upstream read: %v", err)
	}
	if _, err := upstream.Read(make([]byte, 1)); err != io.EOF {
		t.Fatalf("cancelled setup did not close its late connection: %v", err)
	}
	if status := runtime.Status(); status.ActualBackend != "" || status.LastError != "" {
		t.Fatalf("late result changed the shared routing status: %+v", status)
	}
}
