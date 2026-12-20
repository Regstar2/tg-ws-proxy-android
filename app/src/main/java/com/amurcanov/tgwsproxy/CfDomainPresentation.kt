package com.amurcanov.tgwsproxy

internal enum class CfDomainListFilter(val label: Int) {
    ALL(R.string.cf_domain_list_filter_all),
    MANUAL(R.string.cf_list_manual),
    UPSTREAM(R.string.cf_list_cached),
    BUILTIN(R.string.cf_list_builtin),
    COOLDOWN(R.string.cf_list_cooldown),
    FAILED(R.string.cf_list_failed),
    UNCHECKED(R.string.cf_list_unchecked);

    fun select(rows: List<CfDomainHealth>, nowMs: Long): List<CfDomainHealth> = when (this) {
        ALL -> rows
        MANUAL -> rows.filter { it.source == CfDomainSource.MANUAL }
        UPSTREAM -> rows.filter { it.source == CfDomainSource.CACHED_UPSTREAM }
        BUILTIN -> rows.filter { it.source == CfDomainSource.BUILT_IN }
        COOLDOWN -> rows.filter { it.status(nowMs) == CfDomainStatus.COOLDOWN }
        FAILED -> rows.filter { it.status(nowMs) == CfDomainStatus.FAILED }
        UNCHECKED -> rows.filter { it.status(nowMs) == CfDomainStatus.UNCHECKED }
    }
}

internal enum class CfListEmpty { ALL, FILTERED }
internal fun cfListEmpty(total: Int, visible: Int): CfListEmpty? = when {
    total == 0 -> CfListEmpty.ALL
    visible == 0 -> CfListEmpty.FILTERED
    else -> null
}
