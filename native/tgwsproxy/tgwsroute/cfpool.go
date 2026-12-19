package tgwsroute

import (
	"sort"
	"sync"
	"time"
)

type CFFailureKind string

const (
	CFFailureUnknown   CFFailureKind = "unknown"
	CFFailureDNS       CFFailureKind = "dns"
	CFFailureRateLimit CFFailureKind = "http_429"
	CFFailureForbidden CFFailureKind = "http_403"
	CFFailureServer    CFFailureKind = "http_5xx"
	CFFailureTimeout   CFFailureKind = "timeout"
	CFFailureTLS       CFFailureKind = "tls"
	CFFailureWebSocket CFFailureKind = "websocket"
)

const (
	cachedUpstreamDNSCooldownSeconds = 6 * 60 * 60
	cachedUpstreamSourceScoreBonus   = 4
	cfDomainExplorationInterval      = 5
	cfDomainExplorationMaxScoreGap   = 40
	cfPoolEarlyTimeoutCheckSeconds   = 45.0
)

type cfDomainHealthKey struct {
	DC     int
	Domain string
}

type CFDomainHealth struct {
	DC     int
	Domain string
	Source CFDomainSource

	// SuccessCount is the number of successful CF route completions recorded for this endpoint.
	SuccessCount int
	// FailureCount counts failure bursts that actually applied cooldown; duplicate callbacks
	// arriving while that cooldown is active do not increment it.
	FailureCount int
	// ConsecutiveFailures counts sequential, cooldown-applying failure bursts since the last success.
	ConsecutiveFailures int
	LastSuccessAt       float64
	// LastFailureAt and LastFailureReason describe the latest counted failure burst, not a
	// duplicate callback coalesced into an already-active cooldown.
	LastFailureAt     float64
	LastFailureReason CFFailureKind
	// CooldownUntil belongs to the latest counted failure burst and is never extended solely
	// by duplicate callbacks that arrive before it expires.
	CooldownUntil float64
	LastLatencyMs int64
}

type CFDomainCandidate struct {
	Domain string
	Source CFDomainSource
	Score  int
	Health CFDomainHealth
}

type CFDomainSelection struct {
	Candidates        []CFDomainCandidate
	SkippedCooldown   []CFDomainHealth
	SkippedInFlight   []CFDomainHealth
	RetryAfterSeconds float64
}

type CFDomainPool struct {
	mu                   sync.Mutex
	manual               []string
	cachedUpstream       []string
	builtin              []string
	health               map[cfDomainHealthKey]*CFDomainHealth
	inFlight             map[cfDomainHealthKey]struct{}
	dcPreferred          map[int]string
	selectionCount       map[int]uint64
	exhaustionRetryUntil map[int]float64
	cachedCursor         int
	builtinCursor        int
	now                  func() float64
}

func NewCFDomainPool(now func() float64) *CFDomainPool {
	if now == nil {
		now = func() float64 {
			return float64(time.Now().UnixNano()) / 1e9
		}
	}
	return &CFDomainPool{
		health:               make(map[cfDomainHealthKey]*CFDomainHealth),
		inFlight:             make(map[cfDomainHealthKey]struct{}),
		dcPreferred:          make(map[int]string),
		selectionCount:       make(map[int]uint64),
		exhaustionRetryUntil: make(map[int]float64),
		now:                  now,
	}
}

func (p *CFDomainPool) SetBuiltinDomains(domains []string) {
	normalized := NormalizeCFDomains(domains)
	p.mu.Lock()
	p.builtin = normalized
	p.reclassifyRemovedDomainsLocked()
	p.mu.Unlock()
}

func (p *CFDomainPool) SetCachedUpstreamDomains(domains []string) {
	normalized := NormalizeCachedUpstreamCFDomains(domains)
	p.mu.Lock()
	p.cachedUpstream = normalized
	p.reclassifyRemovedDomainsLocked()
	p.mu.Unlock()
}

func (p *CFDomainPool) SetManualDomain(domain string) bool {
	return len(p.SetManualDomains([]string{domain})) > 0
}

func (p *CFDomainPool) SetManualDomains(domains []string) []string {
	normalized := NormalizeCFDomains(domains)
	p.mu.Lock()
	p.manual = normalized
	p.reclassifyRemovedDomainsLocked()
	p.mu.Unlock()
	return normalized
}

func (p *CFDomainPool) ClearManualDomain() {
	p.SetManualDomains(nil)
}

func (p *CFDomainPool) TryReserve(dc int, domain string) bool {
	normalized, ok := NormalizeCFDomain(domain)
	if !ok {
		return false
	}

	p.mu.Lock()
	defer p.mu.Unlock()

	key := cfDomainHealthKey{DC: dc, Domain: normalized}
	health := p.ensureHealthLocked(dc, normalized, p.sourceForLocked(normalized))
	if p.now() < health.CooldownUntil {
		return false
	}
	if _, exists := p.inFlight[key]; exists {
		return false
	}
	p.inFlight[key] = struct{}{}
	return true
}

func (p *CFDomainPool) ReleaseReservation(dc int, domain string) {
	normalized, ok := NormalizeCFDomain(domain)
	if !ok {
		return
	}

	p.mu.Lock()
	delete(p.inFlight, cfDomainHealthKey{DC: dc, Domain: normalized})
	p.mu.Unlock()
}

// MarkFailure records one penalty-bearing failure burst. Once a failure has established
// cooldown, additional callbacks for the same endpoint are coalesced until that cooldown
// expires. TryReserve prevents a legitimate retry from starting during that interval, so
// those callbacks can only belong to attempts that were already in progress when the
// first failure was recorded. A retry after cooldown expiry is counted normally.
func (p *CFDomainPool) MarkFailure(dc int, domain string, kind CFFailureKind, latencyMs int64) CFDomainHealth {
	normalized, ok := NormalizeCFDomain(domain)
	if !ok {
		return CFDomainHealth{}
	}

	p.mu.Lock()
	defer p.mu.Unlock()

	key := cfDomainHealthKey{DC: dc, Domain: normalized}
	source := p.sourceForLocked(normalized)
	health := p.ensureHealthLocked(dc, normalized, source)
	now := p.now()
	if now < health.CooldownUntil {
		delete(p.inFlight, key)
		return *health
	}

	health.FailureCount++
	health.ConsecutiveFailures++
	health.LastFailureAt = now
	health.LastFailureReason = kind
	if latencyMs > 0 {
		health.LastLatencyMs = latencyMs
	}
	health.CooldownUntil = now + cooldownSeconds(kind, health.ConsecutiveFailures)
	if source == CFDomainSourceCachedUpstream && IsCFDNSFailure(kind) {
		health.CooldownUntil = now + cachedUpstreamDNSCooldownSeconds
	}
	delete(p.inFlight, key)
	return *health
}

func (p *CFDomainPool) MarkSuccess(dc int, domain string, latencyMs int64) CFDomainHealth {
	normalized, ok := NormalizeCFDomain(domain)
	if !ok {
		return CFDomainHealth{}
	}

	p.mu.Lock()
	defer p.mu.Unlock()

	health := p.ensureHealthLocked(dc, normalized, p.sourceForLocked(normalized))
	health.SuccessCount++
	health.ConsecutiveFailures = 0
	health.LastSuccessAt = p.now()
	health.CooldownUntil = 0
	if latencyMs > 0 {
		health.LastLatencyMs = latencyMs
	}
	p.dcPreferred[dc] = normalized
	return *health
}

// ResetTimeoutCooldowns drops network-specific penalties after validated connectivity changes.
func (p *CFDomainPool) ResetTimeoutCooldowns() {
	p.mu.Lock()
	defer p.mu.Unlock()
	for _, health := range p.health {
		if health.LastFailureReason == CFFailureTimeout {
			health.CooldownUntil = 0
			health.ConsecutiveFailures = 0
		}
	}
}

func (p *CFDomainPool) ResetCooldowns() {
	p.mu.Lock()
	for _, health := range p.health {
		health.CooldownUntil = 0
		health.ConsecutiveFailures = 0
	}
	p.mu.Unlock()
}

// ScheduleExhaustedTimeoutRetry shortens at most one network timeout if the caller
// exhausted every permitted fallback. It schedules eligibility for an ordinary client
// request; it never starts a dial, overrides restrictions, or creates another worker.
func (p *CFDomainPool) ScheduleExhaustedTimeoutRetry(dc int) bool {
	p.mu.Lock()
	defer p.mu.Unlock()
	now := p.now()
	if now < p.exhaustionRetryUntil[dc] {
		return false
	}

	protected := make(map[string]bool)
	for key, health := range p.health {
		if now < health.CooldownUntil &&
			(health.LastFailureReason == CFFailureForbidden || health.LastFailureReason == CFFailureRateLimit) {
			protected[key.Domain] = true
		}
	}
	for key := range p.inFlight {
		protected[key.Domain] = true
	}

	seen := make(map[string]bool)
	var chosen *CFDomainHealth
	var chosenAt float64
	for _, domains := range [][]string{p.manual, p.cachedUpstream, p.builtin} {
		for _, domain := range domains {
			if seen[domain] {
				continue
			}
			seen[domain] = true
			key := cfDomainHealthKey{DC: dc, Domain: domain}
			if _, busy := p.inFlight[key]; busy {
				return false
			}
			health := p.health[key]
			if health == nil || now >= health.CooldownUntil {
				return false
			}
			if health.LastFailureReason != CFFailureTimeout || protected[domain] {
				continue
			}
			retryAt := maxFloat(now, health.LastFailureAt+cfPoolEarlyTimeoutCheckSeconds)
			if retryAt < health.CooldownUntil && (chosen == nil || retryAt < chosenAt) {
				chosen, chosenAt = health, retryAt
			}
		}
	}
	if chosen == nil {
		return false
	}

	// Do not issue another early probe before the selected endpoint's old window
	// expires, even if the early attempt itself times out.
	p.exhaustionRetryUntil[dc] = chosen.CooldownUntil
	chosen.CooldownUntil = chosenAt
	return true
}

func (p *CFDomainPool) IsCoolingDown(dc int, domain string) bool {
	normalized, ok := NormalizeCFDomain(domain)
	if !ok {
		return false
	}

	p.mu.Lock()
	defer p.mu.Unlock()
	health, exists := p.health[cfDomainHealthKey{DC: dc, Domain: normalized}]
	return exists && p.now() < health.CooldownUntil
}

// AvailabilityForDC observes the pool without advancing rotation or exploration.
func (p *CFDomainPool) AvailabilityForDC(dc int) CFDomainSelection {
	p.mu.Lock()
	defer p.mu.Unlock()
	now := p.now()
	selection := CFDomainSelection{}
	seen := make(map[string]struct{})
	for _, domains := range [][]string{p.manual, p.cachedUpstream, p.builtin} {
		for _, domain := range domains {
			if _, ok := seen[domain]; ok {
				continue
			}
			seen[domain] = struct{}{}
			key := cfDomainHealthKey{DC: dc, Domain: domain}
			health := p.health[key]
			if health != nil && now < health.CooldownUntil {
				selection.SkippedCooldown = append(selection.SkippedCooldown, *health)
				retry := health.CooldownUntil - now
				if selection.RetryAfterSeconds == 0 || retry < selection.RetryAfterSeconds {
					selection.RetryAfterSeconds = retry
				}
			} else if _, ok := p.inFlight[key]; ok {
				selection.SkippedInFlight = append(selection.SkippedInFlight, CFDomainHealth{DC: dc, Domain: domain})
			} else {
				selection.Candidates = append(selection.Candidates, CFDomainCandidate{Domain: domain})
			}
		}
	}
	return selection
}

func (p *CFDomainPool) SelectionForDC(dc int) CFDomainSelection {
	p.mu.Lock()
	defer p.mu.Unlock()

	now := p.now()
	selection := CFDomainSelection{}
	seen := make(map[string]struct{})

	addCandidate := func(domain string, source CFDomainSource) {
		if domain == "" {
			return
		}
		if _, exists := seen[domain]; exists {
			return
		}
		seen[domain] = struct{}{}

		key := cfDomainHealthKey{DC: dc, Domain: domain}
		health := p.ensureHealthLocked(dc, domain, source)
		if now < health.CooldownUntil {
			selection.SkippedCooldown = append(selection.SkippedCooldown, *health)
			retry := health.CooldownUntil - now
			if selection.RetryAfterSeconds == 0 || retry < selection.RetryAfterSeconds {
				selection.RetryAfterSeconds = retry
			}
			return
		}
		if _, exists := p.inFlight[key]; exists {
			selection.SkippedInFlight = append(selection.SkippedInFlight, *health)
			return
		}
		selection.Candidates = append(selection.Candidates, CFDomainCandidate{
			Domain: domain,
			Source: source,
			Score:  scoreHealth(*health, now),
			Health: *health,
		})
	}

	for _, domain := range p.manual {
		addCandidate(domain, CFDomainSourceManual)
	}

	cached := p.rotatedCachedUpstreamLocked()
	builtins := p.rotatedBuiltinsLocked()
	if preferred, ok := p.dcPreferred[dc]; ok {
		switch p.sourceForLocked(preferred) {
		case CFDomainSourceCachedUpstream:
			cached = append([]string{preferred}, cached...)
		case CFDomainSourceBuiltIn:
			builtins = append([]string{preferred}, builtins...)
		}
	}
	for _, domain := range cached {
		addCandidate(domain, CFDomainSourceCachedUpstream)
	}
	for _, domain := range builtins {
		addCandidate(domain, CFDomainSourceBuiltIn)
	}

	sort.SliceStable(selection.Candidates, func(i, j int) bool {
		left := selection.Candidates[i]
		right := selection.Candidates[j]
		if left.Source == CFDomainSourceManual || right.Source == CFDomainSourceManual {
			if left.Source == right.Source {
				return false
			}
			return left.Source == CFDomainSourceManual
		}
		if left.Score != right.Score {
			return left.Score > right.Score
		}
		return sourcePriority(left.Source) < sourcePriority(right.Source)
	})

	p.selectionCount[dc]++
	if p.selectionCount[dc]%cfDomainExplorationInterval == 0 {
		promoteExplorationCandidate(selection.Candidates)
	}

	return selection
}

func (p *CFDomainPool) Snapshot() []CFDomainHealth {
	p.mu.Lock()
	defer p.mu.Unlock()

	out := make([]CFDomainHealth, 0, len(p.health))
	for _, health := range p.health {
		out = append(out, *health)
	}
	sort.Slice(out, func(i, j int) bool {
		if out[i].Source != out[j].Source {
			return sourcePriority(out[i].Source) < sourcePriority(out[j].Source)
		}
		if out[i].Domain != out[j].Domain {
			return out[i].Domain < out[j].Domain
		}
		return out[i].DC < out[j].DC
	})
	return out
}

func (p *CFDomainPool) ensureHealthLocked(dc int, domain string, source CFDomainSource) *CFDomainHealth {
	key := cfDomainHealthKey{DC: dc, Domain: domain}
	if health, ok := p.health[key]; ok {
		health.Source = source
		return health
	}
	health := &CFDomainHealth{
		DC:     dc,
		Domain: domain,
		Source: source,
	}
	p.health[key] = health
	return health
}

func (p *CFDomainPool) sourceForLocked(domain string) CFDomainSource {
	if containsDomain(p.manual, domain) {
		return CFDomainSourceManual
	}
	if containsDomain(p.cachedUpstream, domain) {
		return CFDomainSourceCachedUpstream
	}
	return CFDomainSourceBuiltIn
}

func (p *CFDomainPool) rotatedCachedUpstreamLocked() []string {
	if len(p.cachedUpstream) == 0 {
		return nil
	}
	start := p.cachedCursor % len(p.cachedUpstream)
	p.cachedCursor = (p.cachedCursor + 1) % len(p.cachedUpstream)
	out := append([]string(nil), p.cachedUpstream[start:]...)
	out = append(out, p.cachedUpstream[:start]...)
	return out
}

func (p *CFDomainPool) rotatedBuiltinsLocked() []string {
	if len(p.builtin) == 0 {
		return nil
	}
	start := p.builtinCursor % len(p.builtin)
	p.builtinCursor = (p.builtinCursor + 1) % len(p.builtin)
	out := append([]string(nil), p.builtin[start:]...)
	out = append(out, p.builtin[:start]...)
	return out
}

func (p *CFDomainPool) reclassifyRemovedDomainsLocked() {
	for key, health := range p.health {
		switch {
		case containsDomain(p.manual, key.Domain):
			health.Source = CFDomainSourceManual
		case containsDomain(p.cachedUpstream, key.Domain):
			health.Source = CFDomainSourceCachedUpstream
		case containsDomain(p.builtin, key.Domain):
			health.Source = CFDomainSourceBuiltIn
		default:
			delete(p.health, key)
			delete(p.inFlight, key)
		}
	}
	for key := range p.inFlight {
		if containsDomain(p.manual, key.Domain) || containsDomain(p.cachedUpstream, key.Domain) || containsDomain(p.builtin, key.Domain) {
			continue
		}
		delete(p.inFlight, key)
	}
}

func cooldownSeconds(kind CFFailureKind, consecutive int) float64 {
	progressive := 30.0
	switch {
	case consecutive >= 3:
		progressive = 300
	case consecutive == 2:
		progressive = 120
	}

	switch kind {
	case CFFailureDNS:
		return maxFloat(progressive, 120)
	case CFFailureRateLimit:
		return maxFloat(progressive, 300)
	case CFFailureForbidden:
		return maxFloat(progressive, 600)
	case CFFailureServer:
		return maxFloat(progressive, 120)
	default:
		return progressive
	}
}

func IsCFDNSFailure(kind CFFailureKind) bool {
	return kind == CFFailureDNS
}

func scoreHealth(health CFDomainHealth, now float64) int {
	score := 100
	score += minInt(health.SuccessCount, 3) * 2
	score -= decayedFailurePenalty(health, now)
	if health.LastLatencyMs > 0 {
		score -= minInt(int(health.LastLatencyMs/250), 12)
	}
	if health.LastSuccessAt > 0 && health.LastSuccessAt >= health.LastFailureAt {
		score += recentSuccessBonus(now - health.LastSuccessAt)
	}
	if health.Source == CFDomainSourceCachedUpstream {
		score += cachedUpstreamSourceScoreBonus
	}
	if health.Source == CFDomainSourceManual {
		score += 1000
	}
	return score
}

func recentSuccessBonus(ageSeconds float64) int {
	switch {
	case ageSeconds < 0:
		return 0
	case ageSeconds <= 5*60:
		return 30
	case ageSeconds <= 30*60:
		return 15
	case ageSeconds <= 2*60*60:
		return 5
	default:
		return 0
	}
}

func decayedFailurePenalty(health CFDomainHealth, now float64) int {
	if health.LastFailureAt <= 0 {
		return 0
	}
	ageSeconds := now - health.LastFailureAt
	if ageSeconds < 0 {
		return 0
	}

	penalty := minInt(health.FailureCount, 5)*4 + minInt(health.ConsecutiveFailures, 5)*12
	switch {
	case ageSeconds <= 10*60:
		return penalty
	case ageSeconds <= 60*60:
		return penalty / 2
	case ageSeconds <= 6*60*60:
		return penalty / 4
	default:
		return 0
	}
}

func promoteExplorationCandidate(candidates []CFDomainCandidate) {
	firstNonManual := 0
	for firstNonManual < len(candidates) && candidates[firstNonManual].Source == CFDomainSourceManual {
		firstNonManual++
	}
	if len(candidates)-firstNonManual < 2 {
		return
	}

	bestScore := candidates[firstNonManual].Score
	explorationIndex := -1
	oldestObservation := 0.0
	for i := firstNonManual + 1; i < len(candidates); i++ {
		candidate := candidates[i]
		if bestScore-candidate.Score > cfDomainExplorationMaxScoreGap {
			continue
		}
		observation := maxFloat(candidate.Health.LastSuccessAt, candidate.Health.LastFailureAt)
		if explorationIndex == -1 || observation < oldestObservation {
			explorationIndex = i
			oldestObservation = observation
		}
	}
	if explorationIndex == -1 {
		return
	}

	exploration := candidates[explorationIndex]
	copy(candidates[firstNonManual+1:explorationIndex+1], candidates[firstNonManual:explorationIndex])
	candidates[firstNonManual] = exploration
}

func sourcePriority(source CFDomainSource) int {
	switch source {
	case CFDomainSourceManual:
		return 0
	case CFDomainSourceCachedUpstream:
		return 1
	default:
		return 2
	}
}

func containsDomain(domains []string, target string) bool {
	for _, domain := range domains {
		if domain == target {
			return true
		}
	}
	return false
}

func minInt(a, b int) int {
	if a < b {
		return a
	}
	return b
}

func maxFloat(a, b float64) float64 {
	if a > b {
		return a
	}
	return b
}
