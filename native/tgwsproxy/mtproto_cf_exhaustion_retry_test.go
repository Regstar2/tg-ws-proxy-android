package main

import (
	"context"
	"errors"
	"testing"

	"tg-ws-proxy/mtproxyfrontend"
	"tg-ws-proxy/tgwsroute"
)

func TestMtProtoTimeoutRecheckRequiresExhaustedFallback(t *testing.T) {
	for _, awgAvailable := range []bool{false, true} {
		name := "AWG unavailable"
		if awgAvailable {
			name = "AWG succeeds"
		}
		t.Run(name, func(t *testing.T) {
			withRuntimeSettings(t, func(settings runtimeSettings) runtimeSettings {
				settings.OrderedPolicy = true
				settings.OrderedRoutes = []routeKind{routeCFProxyWS, routeAWGWarp}
				settings.PolicyPresent = true
				settings.AllowCFProxy = true
				settings.AllowAWG = true
				settings.CF.Enabled = true
				return settings
			})
			old := cfPool
			now := 100.0
			cfPool = tgwsroute.NewCFDomainPool(func() float64 { return now })
			t.Cleanup(func() { cfPool = old })
			cfPool.SetBuiltinDomains([]string{"timed.example"})
			cfPool.MarkFailure(2, "timed.example", tgwsroute.CFFailureTimeout, 0)
			now = 131
			cfPool.MarkFailure(2, "timed.example", tgwsroute.CFFailureTimeout, 0)

			awg := &fakeOutboundRouteConnector{backend: mtProtoAWGWarpBackend, err: errors.New("AWG unavailable")}
			if awgAvailable {
				awg.err = nil
				awg.conn = nopConn{}
			}
			connector := &mtProtoRouteConnector{cfProxy: newMtProtoCFProxyConnector(), awg: awg}
			conn, result := connector.Connect(context.Background(), mtproxyfrontend.OutboundRequest{DCID: 2})
			if awg.calls != 1 || (conn != nil && result.Err == nil) != awgAvailable {
				t.Fatalf("unexpected fallback calls=%d result=%+v", awg.calls, result)
			}
			if conn != nil {
				_ = conn.Close()
			}
			now = 176
			if got := cfPool.TryReserve(2, "timed.example"); got == awgAvailable {
				t.Fatalf("early retry eligibility=%t with working fallback=%t", got, awgAvailable)
			}
		})
	}
}
