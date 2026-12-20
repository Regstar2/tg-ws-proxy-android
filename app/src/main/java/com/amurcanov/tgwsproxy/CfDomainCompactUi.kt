package com.amurcanov.tgwsproxy

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import java.text.DateFormat
import java.util.Date

@Composable
internal fun CfProxyDomainsSettingsScreen(
    summary: CfDomainsSummary,
    lastCheckAtMs: Long?,
    upstreamState: CfDomainUpstreamState,
    manualCfDomainsText: String,
    invalidManualCfDomains: List<String>,
    autoUpdateEnabled: Boolean,
    mirrorEnabled: Boolean,
    mirrorUrl: String,
    mirrorValidationError: String?,
    isUpdateRunning: Boolean,
    isProxyRunning: Boolean,
    isDiagRunning: Boolean,
    onManualCfDomainsChange: (String) -> Unit,
    cfProxyNoTls: Boolean,
    onCfProxyNoTlsChange: (Boolean) -> Unit,
    onAutoUpdateChange: (Boolean) -> Unit,
    onMirrorEnabledChange: (Boolean) -> Unit,
    onMirrorUrlChange: (String) -> Unit,
    onTestCfDomains: () -> Unit,
    onUpdateUpstream: () -> Unit,
    onResetCooldown: () -> Unit,
    onTestPrimarySource: () -> Unit,
    onTestMirrorSource: () -> Unit,
    onOpenDomainList: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val g = RegstarUiTokens.geometry
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(g.sm)) {
        DomainPanel {
            Text(
                stringResource(R.string.cf_domain_status_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            DomainSummary(summary, lastCheckAtMs, upstreamState)
            Button(
                onClick = onUpdateUpstream, enabled = !isUpdateRunning,
                shape = g.buttonShape, modifier = Modifier.fillMaxWidth().heightIn(min = g.minTouch),
            ) {
                Text(stringResource(if (isUpdateRunning) R.string.cf_domain_updating else R.string.cf_domain_update_short))
            }
            DomainLink(stringResource(R.string.cf_proxy_domains_open_list), onOpenDomainList, forward = true)
        }
        // Keep the existing transport explanation visible beside its switch.
        DomainPanel {
            SettingsToggleLine(
                label = stringResource(R.string.cf_proxy_no_tls),
                checked = cfProxyNoTls, onCheckedChange = onCfProxyNoTlsChange, enabled = !isProxyRunning,
            )
            DomainDetail(stringResource(R.string.cf_proxy_no_tls_hint))
            if (isProxyRunning) DomainDetail(stringResource(R.string.cf_proxy_no_tls_stop_to_change))
        }
        DomainDisclosure(R.string.cf_domain_check_reset) {
            DomainLink(stringResource(R.string.cf_domains_test), onTestCfDomains, enabled = !isProxyRunning && !isDiagRunning)
            DomainLink(stringResource(R.string.cf_domain_reset_short), onResetCooldown)
        }
        DomainDisclosure(R.string.cf_proxy_domains_sources, forceOpen = mirrorValidationError != null) {
            SettingsToggleLine(stringResource(R.string.cf_domains_auto_update), autoUpdateEnabled, onAutoUpdateChange)
            val host = remember { safeUrlForLog(CfDomainUpdateConfig.PRIMARY_URL) }
            DomainDetail(stringResource(R.string.cf_domain_detail_pair, stringResource(R.string.cf_update_source_primary), host))
            DomainLink(stringResource(R.string.cf_update_test_primary), onTestPrimarySource, enabled = !isUpdateRunning)
            HorizontalDivider()
            SettingsToggleLine(stringResource(R.string.cf_update_mirror_enable), mirrorEnabled, onMirrorEnabledChange)
            OutlinedTextField(
                value = mirrorUrl, onValueChange = onMirrorUrlChange, enabled = mirrorEnabled,
                label = { Text(stringResource(R.string.cf_update_mirror_url)) },
                shape = g.buttonShape, isError = mirrorValidationError != null, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (mirrorValidationError != null) {
                RouteDetailNotice(stringResource(R.string.cf_update_mirror_invalid), error = true, announce = true)
            }
            DomainLink(stringResource(R.string.cf_update_test_mirror), onTestMirrorSource, enabled = !isUpdateRunning && mirrorEnabled)
        }
        DomainDisclosure(R.string.cf_domains_manual, forceOpen = invalidManualCfDomains.isNotEmpty()) {
            OutlinedTextField(
                value = manualCfDomainsText, onValueChange = onManualCfDomainsChange, enabled = !isProxyRunning,
                label = { Text(stringResource(R.string.cf_domain_label)) },
                isError = invalidManualCfDomains.isNotEmpty(), shape = g.buttonShape,
                modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 5,
            )
            if (invalidManualCfDomains.isNotEmpty()) {
                RouteDetailNotice(
                    stringResource(R.string.cf_domains_invalid_entries, invalidManualCfDomains.joinToString(", ")),
                    error = true, announce = true,
                )
            }
        }
    }
}

@Composable
private fun DomainPanel(content: @Composable ColumnScope.() -> Unit) {
    val g = RegstarUiTokens.geometry
    Surface(Modifier.fillMaxWidth(), shape = g.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = g.md, vertical = g.sm),
            verticalArrangement = Arrangement.spacedBy(g.xs), content = content)
    }
}

@Composable
private fun DomainDisclosure(title: Int, forceOpen: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    // A validation failure opens its editor and keeps it open while the user corrects it.
    LaunchedEffect(forceOpen) { if (forceOpen) expanded = true }
    val open = expanded || forceOpen
    val state = stringResource(if (open) R.string.cf_domain_expanded else R.string.cf_domain_collapsed)
    DomainPanel {
        Row(
            Modifier.fillMaxWidth().semantics { stateDescription = state }
                .clickable(enabled = !forceOpen, role = Role.Button) { expanded = !open }
                .heightIn(min = RegstarUiTokens.geometry.minTouch),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Icon(if (open) Icons.Default.KeyboardArrowUp else Icons.Default.ArrowDropDown, contentDescription = null)
        }
        if (open) content()
    }
}

@Composable
private fun DomainLink(label: String, onClick: () -> Unit, enabled: Boolean = true, forward: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val color = if (enabled) colors.primary else colors.onSurfaceVariant
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .heightIn(min = RegstarUiTokens.geometry.minTouch), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = color)
        if (forward) Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = color)
    }
}

@Composable
private fun DomainDetail(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun shortDate(at: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(at))

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DomainSummary(summary: CfDomainsSummary, lastCheck: Long?, upstream: CfDomainUpstreamState) {
    val g = RegstarUiTokens.geometry
    FlowRow(horizontalArrangement = Arrangement.spacedBy(g.md), verticalArrangement = Arrangement.spacedBy(g.xs)) {
        DomainDetail(stringResource(R.string.cf_domain_active_short, summary.activeCount))
        DomainDetail(stringResource(R.string.cf_domain_paused_short, summary.cooldownCount))
        DomainDetail(if (upstream.lastSuccessfulUpdateAtMs > 0) {
            stringResource(R.string.cf_domain_updated, shortDate(upstream.lastSuccessfulUpdateAtMs))
        } else stringResource(R.string.cf_domain_never_updated))
    }
    lastCheck?.takeIf { it > 0 }?.let {
        DomainDetail(stringResource(R.string.cf_domain_detail_pair, stringResource(R.string.cf_domains_last_check), shortDate(it)))
    }
    upstream.lastSuccessfulSource?.let {
        DomainDetail(stringResource(R.string.cf_domain_detail_pair,
            stringResource(R.string.cf_update_last_success_source), stringResource(it.labelKey())))
    }
    upstream.lastError?.takeIf { it.isNotBlank() }?.let {
        RouteDetailNotice(stringResource(R.string.cf_domain_detail_pair,
            stringResource(R.string.cf_domains_last_update_error), it), error = true)
    }
}

@Composable
internal fun CfDomainListScreen(rows: List<CfDomainHealth>, modifier: Modifier = Modifier) {
    val g = RegstarUiTokens.geometry
    var ordinal by rememberSaveable { mutableIntStateOf(CfDomainListFilter.ALL.ordinal) }
    val filter = CfDomainListFilter.entries.getOrElse(ordinal) { CfDomainListFilter.ALL }
    val now = System.currentTimeMillis()
    val filtered = filter.select(rows, now)
    var menu by remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(g.sm)) {
        DomainPanel {
            Box {
                Row(Modifier.fillMaxWidth().testTag("cf.list.filter")
                    .clickable(role = Role.Button) { menu = true }.heightIn(min = g.minTouch),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(g.sm)) {
                    Text(stringResource(R.string.cf_list_filter, stringResource(filter.label)), Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall)
                    Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                }
                SettingsPopupShape {
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        CfDomainListFilter.entries.forEach { choice ->
                            SettingsMenuChoice(stringResource(choice.label), current = choice == filter) {
                                ordinal = choice.ordinal
                                menu = false
                            }
                        }
                    }
                }
            }
            DomainDetail(stringResource(R.string.cf_list_count, filtered.size, rows.size))
        }
        when (cfListEmpty(rows.size, filtered.size)) {
            CfListEmpty.ALL -> RouteDetailNotice(stringResource(R.string.cf_list_empty))
            CfListEmpty.FILTERED -> DomainPanel {
                DomainDetail(stringResource(R.string.cf_list_no_matches))
                DomainLink(stringResource(R.string.cf_list_clear), onClick = { ordinal = CfDomainListFilter.ALL.ordinal })
            }
            null -> Surface(
                modifier = Modifier.fillMaxWidth().weight(1f),
                shape = g.shapes.large,
                color = MaterialTheme.colorScheme.surface,
            ) {
                LazyColumn(Modifier.fillMaxSize()) {
                    itemsIndexed(filtered, key = { _, row -> row.source.name + ":" + row.domain }) { index, row ->
                        if (index > 0) HorizontalDivider(modifier = Modifier.padding(horizontal = g.md))
                        DomainHealthLine(row, now)
                    }
                }
            }
        }
    }
}

@Composable
private fun DomainHealthLine(row: CfDomainHealth, now: Long) {
    val g = RegstarUiTokens.geometry
    val statusText = stringResource(when (row.status(now)) {
        CfDomainStatus.OK -> R.string.cf_list_status_good
        CfDomainStatus.FAILED -> R.string.cf_list_status_failed
        CfDomainStatus.COOLDOWN -> R.string.cf_list_cooldown
        CfDomainStatus.UNCHECKED -> R.string.cf_list_status_unchecked
    })
    val sourceText = stringResource(when (row.source) {
        CfDomainSource.MANUAL -> R.string.cf_list_from_manual
        CfDomainSource.BUILT_IN -> R.string.cf_list_from_builtin
        CfDomainSource.CACHED_UPSTREAM -> R.string.cf_list_from_cache
    })
    Column(Modifier.fillMaxWidth().padding(horizontal = g.md, vertical = g.sm)
        .semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(g.xs)) {
        Text(row.domain, style = MaterialTheme.typography.titleSmall)
        val latency = row.lastLatencyMs?.let { stringResource(R.string.cf_list_time, it) }
        DomainDetail(listOfNotNull(sourceText, statusText, latency).joinToString(" · "))
        row.lastFailureReason?.takeIf { it.isNotBlank() }?.let {
            DomainDetail(stringResource(R.string.cf_domain_detail_pair, stringResource(R.string.cf_domains_last_error), it))
        }
        row.cooldownUntilMs?.takeIf { it > now }?.let {
            DomainDetail(stringResource(R.string.cf_list_cooldown_until, shortDate(it)))
        }
    }
}
