package com.amurcanov.tgwsproxy

import org.junit.Assert.assertEquals
import org.junit.Test

class CfDomainPresentationTest {
    private val now = 100L
    private val manual = CfDomainHealth("one.example", CfDomainSource.MANUAL, lastSuccessAtMs = 50)
    private val upstream = CfDomainHealth("two.example", CfDomainSource.CACHED_UPSTREAM, lastFailureAtMs = 30)
    private val cooling = CfDomainHealth("three.example", CfDomainSource.BUILT_IN, lastFailureAtMs = 80, cooldownUntilMs = 105)
    private val fresh = CfDomainHealth("four.example", CfDomainSource.BUILT_IN)
    private val rows = listOf(manual, upstream, cooling, fresh)

    @Test fun allFiltersRespectExistingHealthAndDoNotReorderOrMergeRows() {
        val expected = mapOf(
            CfDomainListFilter.ALL to rows, CfDomainListFilter.MANUAL to listOf(manual),
            CfDomainListFilter.UPSTREAM to listOf(upstream), CfDomainListFilter.BUILTIN to listOf(cooling, fresh),
            CfDomainListFilter.COOLDOWN to listOf(cooling), CfDomainListFilter.FAILED to listOf(upstream),
            CfDomainListFilter.UNCHECKED to listOf(fresh),
        )
        for (f in CfDomainListFilter.entries) assertEquals(expected.getValue(f), f.select(rows, now))
        assertEquals(listOf(upstream, cooling), CfDomainListFilter.FAILED.select(rows, 105))
    }

    @Test fun distinguishEmptyInventoryFromNoFilterMatches() {
        assertEquals(CfListEmpty.ALL, cfListEmpty(0, 0))
        assertEquals(CfListEmpty.FILTERED, cfListEmpty(4, 0))
        assertEquals(null, cfListEmpty(4, 1))
    }
}
