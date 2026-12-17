package tgwsroute

import "testing"

func TestExhaustedTimeoutPoolSchedulesOneBoundedRetry(t *testing.T) {
	now := 100.0
	pool := NewCFDomainPool(func() float64 { return now })
	pool.SetBuiltinDomains([]string{"timed.example", "limited.example", "denied.example", "dns.example"})
	pool.MarkFailure(2, "timed.example", CFFailureTimeout, 0)
	now = 131
	timeout := pool.MarkFailure(2, "timed.example", CFFailureTimeout, 0)
	limited := pool.MarkFailure(2, "limited.example", CFFailureRateLimit, 0)
	pool.MarkFailure(2, "denied.example", CFFailureForbidden, 0)
	pool.MarkFailure(2, "dns.example", CFFailureDNS, 0)

	if !pool.ScheduleExhaustedTimeoutRetry(2) {
		t.Fatal("expected one early recheck for the timeout")
	}
	if pool.ScheduleExhaustedTimeoutRetry(2) {
		t.Fatal("second early recheck must not be scheduled in the same window")
	}
	now = timeout.LastFailureAt + 44
	if pool.TryReserve(2, "timed.example") {
		t.Fatal("recheck happened before 45 seconds")
	}
	now++
	if !pool.TryReserve(2, "timed.example") || pool.TryReserve(2, "timed.example") {
		t.Fatal("expected exactly one reservation after 45 seconds")
	}
	pool.MarkFailure(2, "timed.example", CFFailureTimeout, 0)
	if pool.ScheduleExhaustedTimeoutRetry(2) {
		t.Fatal("failed early recheck must not restart the loop")
	}
	for _, domain := range []string{"limited.example", "denied.example", "dns.example"} {
		if pool.TryReserve(2, domain) {
			t.Errorf("%s unexpectedly became eligible", domain)
		}
	}
	now = limited.CooldownUntil - 1
	if pool.TryReserve(2, "limited.example") {
		t.Fatal("429 cooldown was shortened")
	}
}

func TestExhaustedTimeoutPoolDoesNotScheduleWithHealthyOrInFlightCandidate(t *testing.T) {
	now := 100.0
	pool := NewCFDomainPool(func() float64 { return now })
	pool.SetBuiltinDomains([]string{"timed.example", "other.example"})
	pool.MarkFailure(2, "timed.example", CFFailureTimeout, 0)
	now = 131
	pool.MarkFailure(2, "timed.example", CFFailureTimeout, 0)
	if pool.ScheduleExhaustedTimeoutRetry(2) {
		t.Fatal("healthy candidate is available")
	}
	if !pool.TryReserve(2, "other.example") {
		t.Fatal("expected a reservation")
	}
	if pool.ScheduleExhaustedTimeoutRetry(2) {
		t.Fatal("an attempt is already in flight; do not schedule parallel retry")
	}
	pool.ReleaseReservation(2, "other.example")
	pool.MarkFailure(2, "other.example", CFFailureRateLimit, 0)
	pool.MarkFailure(3, "timed.example", CFFailureForbidden, 0)
	if pool.ScheduleExhaustedTimeoutRetry(2) {
		t.Fatal("another DC has an active forbidden response for that domain")
	}
}
