package main

import (
	"bytes"
	"context"
	"encoding/base64"
	"errors"
	"io"
	"net"
	"strings"
	"testing"
	"time"

	"tg-ws-proxy/mtproxyfrontend"
)

func TestRFC1929RouteDoesNotDowngradeOrSendConnectOnAuthFailure(t *testing.T) {
	// Entirely synthetic fixture; no endpoint outside this process is contacted.
	frame := []byte{1, 3, 'u', '|', 'x', 2, 0xc3, 0xa9}
	for _, tc := range []struct {
		name                    string
		method, version, status byte
		success                 bool
	}{
		{"success", 2, 1, 0, true}, {"denied", 2, 1, 1, false}, {"bad_version", 2, 5, 0, false},
		{"downgrade", 0, 1, 0, false}, {"no_acceptable_method", 255, 1, 0, false},
	} {
		t.Run(tc.name, func(t *testing.T) {
			l, err := net.Listen("tcp4", "127.0.0.1:0")
			if err != nil {
				t.Fatal(err)
			}
			defer l.Close()
			enc := base64.RawURLEncoding.EncodeToString
			raw := "@route_order=" + string(socksRouteA) + ",@custom_socks5_routes=" + string(socksRouteA) + "|" + enc([]byte("proxy.example")) + "|1080|auth|" + enc(frame)
			_, s, err := parseRuntimeConfig(raw)
			if err != nil {
				t.Fatal("valid authenticated route was rejected")
			}
			ep := s.CustomSocks5[socksRouteA]
			ep.host = "127.0.0.1"
			ep.port = l.Addr().(*net.TCPAddr).Port
			ep.allowLoopbackForTest = true
			s.CustomSocks5[socksRouteA] = ep
			withRuntimeSettings(t, func(runtimeSettings) runtimeSettings { return s })
			done := make(chan error, 1)
			go func() {
				done <- func() error {
					c, e := l.Accept()
					if e != nil {
						return e
					}
					defer c.Close()
					c.SetDeadline(time.Now().Add(4 * time.Second))
					expect := func(want []byte) bool {
						got := make([]byte, len(want))
						_, e := io.ReadFull(c, got)
						return e == nil && bytes.Equal(got, want)
					}
					if !expect([]byte{5, 1, 2}) {
						return errors.New("wrong method offer")
					}
					if _, e = c.Write([]byte{5, tc.method}); e != nil {
						return e
					}
					if tc.method == 2 {
						if !expect(frame) {
							return errors.New("invalid subnegotiation frame")
						}
						if _, e = c.Write([]byte{tc.version, tc.status}); e != nil {
							return e
						}
					}
					if !tc.success {
						var one [1]byte
						n, e := c.Read(one[:])
						if n != 0 || e != io.EOF {
							return errors.New("did not close cleanly before CONNECT")
						}
						return nil
					}
					var connect [10]byte
					if _, e = io.ReadFull(c, connect[:]); e != nil || !bytes.Equal(connect[:4], []byte{5, 1, 0, 1}) {
						return errors.New("missing TCP CONNECT")
					}
					if _, e = c.Write([]byte{5, 0, 0, 1, 127, 0, 0, 1, 0, 0}); e != nil {
						return e
					}
					if !expect([]byte("fixture-relay")) {
						return errors.New("relay did not arrive")
					}
					_, e = c.Write([]byte("ok"))
					return e
				}()
			}()
			conn, result := (&mtProtoRouteConnector{}).Connect(context.Background(), mtproxyfrontend.OutboundRequest{DCID: 2, RelayInit: []byte("fixture-relay")})
			if tc.success {
				if conn == nil || result.Err != nil || result.ActualBackend != string(socksRouteA) {
					t.Fatal("strict authenticated route failed")
				}
				defer conn.Close()
				got := make([]byte, 2)
				if _, err = io.ReadFull(conn, got); err != nil || string(got) != "ok" {
					t.Fatal("reverse relay failed")
				}
			} else if conn != nil || result.Err == nil || result.FallbackUsed {
				t.Fatal("failed authentication did not fail closed")
			}
			if err := <-done; err != nil {
				t.Fatal(err)
			}
		})
	}
}

func TestIsolatedAdbSocksFixtureDoesNotRelaxOtherEndpointChecks(t *testing.T) {
	for _, tc := range []struct {
		host, port string
		allowed    bool
	}{
		{"127.0.0.1", "41080", socks5AdbFixtureBuild}, {"127.0.0.1", "10808", false},
		{"127.0.0.2", "41080", false}, {"::1", "41080", false}, {"localhost", "41080", false},
		{"0.0.0.0", "41080", false}, {"192.0.2.1", "1080", true},
	} {
		host := base64.RawURLEncoding.EncodeToString([]byte(tc.host))
		_, err := parseCustomSocks5Endpoints(string(socksRouteA) + "|" + host + "|" + tc.port)
		if (err == nil) != tc.allowed {
			t.Fatalf("unexpected endpoint acceptance: %s:%s", tc.host, tc.port)
		}
	}
	if socks5AdbFixtureBuild && startSocks5Proxy("127.0.0.1", 41080, "", false) == 0 {
		t.Fatal("fixture accepted own listener")
	}
}

func TestRFC1929RejectsMalformedCredentialFrames(t *testing.T) {
	base := string(socksRouteA) + "|cHJveHkuZXhhbXBsZQ|1080|auth|"
	for _, s := range []string{"", "!", "AA", strings.Repeat("x", 700), base64.RawURLEncoding.EncodeToString([]byte{1, 0, 1, 'p'}), base64.RawURLEncoding.EncodeToString([]byte{1, 1, 'u', 0}), base64.RawURLEncoding.EncodeToString([]byte{1, 1, 'u', 1, 'p', 'x'})} {
		if _, err := parseCustomSocks5Endpoints(base + s); err == nil {
			t.Fatal("invalid credentials accepted")
		}
	}
}
