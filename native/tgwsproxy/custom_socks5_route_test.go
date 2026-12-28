package main

import (
	"bytes"
	"context"
	"encoding/base64"
	"errors"
	"io"
	"net"
	"reflect"
	"testing"
	"time"

	"tg-ws-proxy/mtproxyfrontend"
)

const socksRouteA routeKind = "socks5_11111111-1111-4111-8111-111111111111"
const socksRouteB routeKind = "socks5_22222222-2222-4222-8222-222222222222"

func TestCustomSocks5RuntimeTokensAndStrictOrder(t *testing.T) {
	host := base64.RawURLEncoding.EncodeToString([]byte("proxy.example"))
	raw := "@route_order=" + string(socksRouteB) + "|" + string(socksRouteA) + "|cf_proxy_ws,@route_cf_proxy_ws=1,@custom_socks5_routes=" + string(socksRouteA) + "|" + host + "|1080~" + string(socksRouteB) + "|" + host + "|1081"
	_, s, err := parseRuntimeConfig(raw)
	if err != nil {
		t.Fatal(err)
	}
	want := []routeKind{socksRouteB, socksRouteA, routeCFProxyWS}
	if !reflect.DeepEqual(s.OrderedRoutes, want) || s.CustomSocks5[socksRouteB].port != 1081 {
		t.Fatalf("route IDs/order lost")
	}
	if err := validateMtProtoRequestedRoutes(s); err != nil {
		t.Fatal(err)
	}
	if transportForRoute(socksRouteA) != "tcp" || isRouteAllowedByPolicy(s, routeTCPFallback) {
		t.Fatal("wrong transport or implicit fallback")
	}
	_, s, err = parseRuntimeConfig("@route_order=" + string(socksRouteA))
	if err != nil {
		t.Fatal(err)
	}
	if validateMtProtoRequestedRoutes(s) == nil {
		t.Fatal("missing SOCKS5 configuration incorrectly accepted")
	}
	_, _, err = parseRuntimeConfig("@custom_socks5_routes=" + string(socksRouteA) + "|" + host + "|99999")
	if err == nil {
		t.Fatal("invalid port accepted")
	}
}

func localSocksFixture(t *testing.T, methods byte, payload []byte, replyCode byte) (customSocks5Endpoint, <-chan error) {
	t.Helper()
	listener, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { _ = listener.Close() })
	done := make(chan error, 1)
	go func() {
		c, err := listener.Accept()
		if err != nil {
			done <- err
			return
		}
		defer c.Close()
		_ = c.SetDeadline(time.Now().Add(5 * time.Second))
		var greeting [3]byte
		if _, err := io.ReadFull(c, greeting[:]); err != nil || greeting != [3]byte{5, 1, 0} {
			done <- errors.New("wrong greeting")
			return
		}
		_, _ = c.Write([]byte{5, methods})
		if methods != 0 {
			done <- nil
			return
		}
		var hdr [4]byte
		if _, err := io.ReadFull(c, hdr[:]); err != nil || hdr[0] != 5 || hdr[1] != 1 || hdr[2] != 0 {
			done <- errors.New("wrong CONNECT header")
			return
		}
		n := 0
		switch hdr[3] {
		case 1:
			n = 4
		case 4:
			n = 16
		case 3:
			var l [1]byte
			if _, err := io.ReadFull(c, l[:]); err != nil {
				done <- err
				return
			}
			n = int(l[0])
		default:
			done <- errors.New("bad address type")
			return
		}
		if _, err := io.ReadFull(c, make([]byte, n+2)); err != nil {
			done <- err
			return
		}
		_, _ = c.Write([]byte{5, replyCode, 0, 1, 127, 0, 0, 1, 0, 0})
		if replyCode != 0 {
			done <- nil
			return
		}
		got := make([]byte, len(payload))
		if _, err := io.ReadFull(c, got); err != nil || !bytes.Equal(got, payload) {
			done <- errors.New("relay init mismatch")
			return
		}
		if _, err := c.Write([]byte("relay-response")); err != nil {
			done <- err
			return
		}
		done <- nil
	}()
	return customSocks5Endpoint{host: "127.0.0.1", port: listener.Addr().(*net.TCPAddr).Port, allowLoopbackForTest: true}, done
}

func TestCustomSocks5ActualHandshakeAndFallback(t *testing.T) {
	payload := bytes.Repeat([]byte{0x55}, 64)
	failed, failedDone := localSocksFixture(t, 2, nil, 0) // authentication not supported.
	good, goodDone := localSocksFixture(t, 0, payload, 0)
	_, s, err := parseRuntimeConfig("@route_order=" + string(socksRouteA) + "|" + string(socksRouteB) + "|cf_proxy_ws,@route_cf_proxy_ws=1")
	if err != nil {
		t.Fatal(err)
	}
	s.CustomSocks5 = map[routeKind]customSocks5Endpoint{socksRouteA: failed, socksRouteB: good}
	withRuntimeSettings(t, func(runtimeSettings) runtimeSettings { return s })
	cf := &fakeOutboundRouteConnector{backend: mtProtoCFProxyBackend, conn: nopConn{}}
	tcp := &fakeOutboundRouteConnector{backend: mtProtoDirectBackend, conn: nopConn{}}
	conn, result := (&mtProtoRouteConnector{cfProxy: cf, tcp: tcp}).Connect(context.Background(), mtproxyfrontend.OutboundRequest{DCID: 2, RelayInit: payload})
	if conn == nil || result.Err != nil {
		t.Fatalf("connect: %+v", result)
	}
	defer conn.Close()
	if result.SelectedBackend != string(socksRouteA) || result.ActualBackend != string(socksRouteB) || !result.FallbackUsed || cf.calls != 0 || tcp.calls != 0 {
		t.Fatalf("route truth %+v", result)
	}
	response := make([]byte, len("relay-response"))
	if _, err := io.ReadFull(conn, response); err != nil || string(response) != "relay-response" {
		t.Fatal("relay bytes unavailable")
	}
	if err := <-failedDone; err != nil {
		t.Fatal(err)
	}
	if err := <-goodDone; err != nil {
		t.Fatal(err)
	}
}

func TestCustomSocks5FailureFallsBackOnlyWhenPermitted(t *testing.T) {
	for _, fallback := range []bool{false, true} {
		upstream, done := localSocksFixture(t, 0, nil, 5)
		order := string(socksRouteA)
		if fallback {
			order += "|cf_proxy_ws"
		}
		_, s, err := parseRuntimeConfig("@route_order=" + order + ",@route_cf_proxy_ws=1")
		if err != nil {
			t.Fatal(err)
		}
		s.CustomSocks5 = map[routeKind]customSocks5Endpoint{socksRouteA: upstream}
		withRuntimeSettings(t, func(runtimeSettings) runtimeSettings { return s })
		cf := &fakeOutboundRouteConnector{backend: mtProtoCFProxyBackend, conn: nopConn{}}
		tcp := &fakeOutboundRouteConnector{backend: mtProtoDirectBackend, conn: nopConn{}}
		conn, result := (&mtProtoRouteConnector{cfProxy: cf, tcp: tcp}).Connect(context.Background(), mtproxyfrontend.OutboundRequest{DCID: 2})
		if fallback {
			if conn == nil || result.ActualBackend != mtProtoCFProxyBackend || !result.FallbackUsed || cf.calls != 1 {
				t.Fatalf("expected CF fallback: %+v", result)
			}
			_ = conn.Close()
		} else if conn != nil || result.Err == nil || cf.calls != 0 || result.FallbackUsed {
			t.Fatalf("strict route bypass: %+v", result)
		}
		if tcp.calls != 0 {
			t.Fatal("implicit direct TCP")
		}
		if err := <-done; err != nil {
			t.Fatal(err)
		}
	}
}

func TestCustomSocks5CancellationBoundsHandshake(t *testing.T) {
	listener, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	defer listener.Close()
	done := make(chan struct{})
	go func() {
		defer close(done)
		c, err := listener.Accept()
		if err != nil {
			return
		}
		defer c.Close()
		_, _ = io.Copy(io.Discard, c)
	}()
	ctx, cancel := context.WithTimeout(context.Background(), 100*time.Millisecond)
	defer cancel()
	start := time.Now()
	conn, err := openCustomSocks5(ctx, customSocks5Endpoint{host: "127.0.0.1", port: listener.Addr().(*net.TCPAddr).Port, allowLoopbackForTest: true}, "198.51.100.1", 443, nil)
	if conn != nil || err == nil || time.Since(start) > time.Second {
		t.Fatalf("cancel failed: %v", err)
	}
	select {
	case <-done:
	case <-time.After(time.Second):
		t.Fatal("cancel leaked connection")
	}
}

func TestCustomSocks5CompatibilityFrontendRelaysViaSelectedEndpoint(t *testing.T) {
	payload := bytes.Repeat([]byte{0x42}, 64)
	upstream, upstreamDone := localSocksFixture(t, 0, payload, 0)
	_, settings, err := parseRuntimeConfig("@route_order=" + string(socksRouteA))
	if err != nil {
		t.Fatal(err)
	}
	settings.CustomSocks5 = map[routeKind]customSocks5Endpoint{socksRouteA: upstream}
	withRuntimeSettings(t, func(runtimeSettings) runtimeSettings { return settings })
	client, peer := net.Pipe()
	defer peer.Close()
	_ = peer.SetDeadline(time.Now().Add(2 * time.Second))
	ctx, cancel := context.WithTimeout(context.Background(), 2*time.Second)
	defer cancel()
	done := make(chan bool, 1)
	session := &initSession{original: payload, dc: 2, dcOk: true, dcFromInitOk: true}
	go func() {
		defer client.Close()
		done <- runRouteChain(ctx, client, session, "custom-test", "192.0.2.1", 443, []routeKind{socksRouteA})
	}()
	got := make([]byte, len("relay-response"))
	if _, err := io.ReadFull(peer, got); err != nil || string(got) != "relay-response" {
		t.Fatalf("compat relay: %v", err)
	}
	_ = peer.Close()
	select {
	case success := <-done:
		if !success {
			t.Fatal("compat route failed")
		}
	case <-time.After(2 * time.Second):
		t.Fatal("compat relay did not finish")
	}
	if err := <-upstreamDone; err != nil {
		t.Fatal(err)
	}
}

func TestCustomSocks5CompatibilityPriorityPrecedesDirectOnlyWhenOrdered(t *testing.T) {
	_, s, err := parseRuntimeConfig("@route_order=" + string(socksRouteA) + "|direct_ws|" + string(socksRouteB) + "|cf_proxy_ws,@route_direct_ws=1,@route_cf_proxy_ws=1")
	if err != nil {
		t.Fatal(err)
	}
	if got := primaryRoutesBeforeDirectWS(s.Mode, s); !reflect.DeepEqual(got, []routeKind{socksRouteA}) {
		t.Fatalf("pre-direct routes: %v", got)
	}
}

func TestCustomSocks5ResolvedLoopbackRejectsBeforeHandshake(t *testing.T) {
	listener, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	defer listener.Close()
	received := make(chan int, 1)
	go func() {
		conn, err := listener.Accept()
		if err != nil {
			received <- -1
			return
		}
		defer conn.Close()
		_ = conn.SetReadDeadline(time.Now().Add(time.Second))
		var greeting [3]byte
		n, _ := conn.Read(greeting[:])
		received <- n
	}()
	endpoint := customSocks5Endpoint{host: "127.0.0.1", port: listener.Addr().(*net.TCPAddr).Port}
	conn, err := openCustomSocks5(context.Background(), endpoint, "198.51.100.1", 443, nil)
	if conn != nil || err == nil || err.Error() != "socks5_endpoint_loopback" {
		t.Fatalf("loopback guard: %v", err)
	}
	select {
	case n := <-received:
		if n != 0 {
			t.Fatalf("sent SOCKS greeting to loopback: %d bytes", n)
		}
	case <-time.After(time.Second):
		t.Fatal("connection not closed promptly")
	}
}
