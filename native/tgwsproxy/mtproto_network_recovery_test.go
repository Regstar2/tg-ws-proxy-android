package main

import (
	"testing"
	"time"
)

func TestNetworkRecoveryClearsOnlyLiteralIPDialTimeouts(t *testing.T) {
	now := time.Unix(100, 0)
	cases := []struct {
		target string
		reason string
		clear  bool
	}{
		{"192.0.2.1", directTCPFailureTimeout, true},
		{"2001:db8::1", directTCPFailureTimeout, true},
		{"192.0.2.2", directTCPFailureConnectionRefused, false},
		{"192.0.2.3", directTCPFailureNetworkUnreachable, false},
		// A name-based timeout could be from DNS rather than the TCP dial.
		{"host.example", directTCPFailureTimeout, false},
	}
	before := make(map[string]directTCPHealthState)
	for _, tc := range cases {
		markDirectTCPSuccess(2, tc.target, 443)
		target := tc.target
		t.Cleanup(func() { markDirectTCPSuccess(2, target, 443) })
		before[target] = markDirectTCPFailure(2, target, 443, tc.reason, now)
	}

	ResetNetworkTimeouts()
	for _, tc := range cases {
		state, cooling := activeDirectTCPCooldown(2, tc.target, 443, now.Add(time.Second))
		if tc.clear {
			if cooling || state.ConsecutiveFailures != 0 {
				t.Errorf("%s: prior network timeout survived recovery: %+v", tc.target, state)
			}
		} else if !cooling || state != before[tc.target] {
			t.Errorf("%s: unrelated cooldown changed: got %+v, want %+v", tc.target, state, before[tc.target])
		}
	}
}
