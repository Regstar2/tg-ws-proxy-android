package tgwsroute

import "testing"

func TestCFDomainPoolResetTimeoutCooldownsPreservesProviderAndDNSLimits(t *testing.T) {
	now := 100.0
	pool := NewCFDomainPool(func() float64 { return now })
	pool.SetBuiltinDomains([]string{"timeout.example", "limited.example", "denied.example", "dns.example", "busy.example"})
	pool.MarkFailure(2, "timeout.example", CFFailureTimeout, 0)
	pool.MarkFailure(2, "limited.example", CFFailureRateLimit, 0)
	pool.MarkFailure(2, "denied.example", CFFailureForbidden, 0)
	pool.MarkFailure(2, "dns.example", CFFailureDNS, 0)
	if !pool.TryReserve(2, "busy.example") {
		t.Fatal("expected reservation")
	}

	pool.ResetTimeoutCooldowns()

	if !pool.TryReserve(2, "timeout.example") {
		t.Fatal("local timeout should be cleared on network recovery")
	}
	for _, domain := range []string{"limited.example", "denied.example", "dns.example", "busy.example"} {
		if pool.TryReserve(2, domain) {
			t.Errorf("%s unexpectedly became eligible", domain)
		}
	}
}
