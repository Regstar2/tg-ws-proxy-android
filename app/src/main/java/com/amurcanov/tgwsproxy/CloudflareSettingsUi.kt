package com.amurcanov.tgwsproxy

import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.amurcanov.tgwsproxy.worker.WorkerEndpoint
import com.amurcanov.tgwsproxy.worker.WorkerPoolSettingsScreen
import com.amurcanov.tgwsproxy.worker.WorkerValidationError
import java.text.DateFormat
import java.util.Date

enum class CloudflareSettingsPage {
    OVERVIEW,
    WORKER_POOL,
    PROXY_DOMAINS,
    DOMAIN_LIST,
    AWG_WARP_PROFILES,
    AWG_WARP_CREATE,
    AWG_WARP_PROFILE_DETAILS,
    CUSTOM_SOCKS5,
}

data class CfDomainsSummary(
    val activeCount: Int,
    val cooldownCount: Int,
    val manualCount: Int,
    val upstreamCount: Int,
    val builtInCount: Int,
    val totalRows: Int,
)

@Composable
internal fun CloudflareSettingsScreen(
    page: CloudflareSettingsPage,
    onPageChange: (CloudflareSettingsPage) -> Unit,
    isProxyRunning: Boolean,
    warpProfilesState: AwgWarpProfilesUiState?,
    workerDomainText: String,
    workerEnabled: Boolean,
    workerTransport: com.amurcanov.tgwsproxy.worker.WorkerTransport,
    workerNormalizeHint: String?,
    workerPoolEnabled: Boolean,
    workerPoolWorkers: List<WorkerEndpoint>,
    workerPoolUiState: com.amurcanov.tgwsproxy.worker.WorkerPoolUiState,
    onWorkerDomainChange: (String) -> Unit,
    onWorkerDomainBlur: () -> Unit,
    onWorkerEnabledChange: (Boolean) -> Unit,
    onWorkerTransportChange: (com.amurcanov.tgwsproxy.worker.WorkerTransport) -> Unit,
    onWorkerPoolEnabledChange: (Boolean) -> Unit,
    workerDestinationMode: com.amurcanov.tgwsproxy.worker.WorkerDestinationMode,
    flowsealMediaFixEnabled: Boolean,
    flowsealMediaFixDcText: String,
    flowsealMediaFixIpText: String,
    flowsealDcOnlyEnabled: Boolean,
    onFlowsealDcOnlyEnabledChange: (Boolean) -> Unit,
    onWorkerDestinationModeChange: (com.amurcanov.tgwsproxy.worker.WorkerDestinationMode) -> Unit,
    onFlowsealMediaFixEnabledChange: (Boolean) -> Unit,
    onFlowsealMediaFixDcChange: (String) -> Unit,
    onFlowsealMediaFixIpChange: (String) -> Unit,
    onFlowsealDestinationSettingsBlur: () -> Unit,
    onSelectionStrategyChange: (com.amurcanov.tgwsproxy.worker.WorkerSelectionStrategy) -> Unit,
    onSelectWorker: (String) -> Unit,
    onAddWorker: (name: String, url: String, enabled: Boolean, priority: Int, transport: com.amurcanov.tgwsproxy.worker.WorkerTransport) -> WorkerValidationError?,
    onUpdateWorker: (WorkerEndpoint) -> WorkerValidationError?,
    onDeleteWorker: (String) -> Unit,
    onSetWorkerEnabled: (String, Boolean) -> Unit,
    onCheckWorker: (String) -> Unit,
    onCheckAllWorkers: () -> Unit,
    onWorkerPoolScreenOpened: () -> Unit = {},
    onOpenDiagnosticsFromWorkerPool: () -> Unit = {},
    onTestWorker: () -> Unit,
    onOpenWorkerHelp: () -> Unit,
    manualCfDomainsText: String,
    invalidManualCfDomains: List<String>,
    onManualCfDomainsChange: (String) -> Unit,
    cfProxyNoTls: Boolean,
    onCfProxyNoTlsChange: (Boolean) -> Unit,
    cfDomainRows: List<CfDomainHealth>,
    cfDomainLastCheckAtMs: Long?,
    upstreamState: CfDomainUpstreamState,
    autoUpdateEnabled: Boolean,
    mirrorEnabled: Boolean,
    mirrorUrl: String,
    mirrorValidationError: String?,
    isUpdateRunning: Boolean,
    isDiagRunning: Boolean,
    onAutoUpdateChange: (Boolean) -> Unit,
    onMirrorEnabledChange: (Boolean) -> Unit,
    onMirrorUrlChange: (String) -> Unit,
    onTestCfDomains: () -> Unit,
    onUpdateUpstream: () -> Unit,
    onResetCooldown: () -> Unit,
    onTestPrimarySource: () -> Unit,
    onTestMirrorSource: () -> Unit,
    overviewFooter: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
    customProxies: List<CustomSocks5Proxy> = emptyList(),
    onCustomProxiesChange: (List<CustomSocks5Proxy>) -> CustomSocks5Error? = { CustomSocks5Error.HOST },
) {
    val summary = rememberCfDomainsSummary(cfDomainRows, upstreamState, manualCfDomainsText)
    var selectedAwgProfileId by rememberSaveable { mutableStateOf<String?>(null) }

    when (page) {
        CloudflareSettingsPage.OVERVIEW -> {
            val hasWorker = WorkerDomain.normalize(workerDomainText).isNotBlank() || workerPoolWorkers.any { it.enabled }
            CloudflareOverviewContent(
                modifier = modifier,
                domainsSummary = stringResource(R.string.cf_hub_domain_counts, summary.activeCount, summary.cooldownCount),
                workerSummary = if (workerPoolEnabled) {
                    stringResource(R.string.cf_hub_worker_count, workerPoolWorkers.size)
                } else {
                    stringResource(if (hasWorker) R.string.cf_worker_status_configured else R.string.cf_worker_status_not_configured)
                },
                warpSummary = awgOverviewSummary(),
                canCheck = !isProxyRunning && !isDiagRunning,
                onOpenWorkerPool = { onPageChange(CloudflareSettingsPage.WORKER_POOL) },
                onOpenProxyDomains = { onPageChange(CloudflareSettingsPage.PROXY_DOMAINS) },
                onOpenAwgWarp = { onPageChange(CloudflareSettingsPage.AWG_WARP_PROFILES) },
                customSummary = stringResource(R.string.custom_socks5_summary, customProxies.count { it.visible }, customProxies.size),
                onOpenCustom = { onPageChange(CloudflareSettingsPage.CUSTOM_SOCKS5) },
                onTestCfDomains = onTestCfDomains,
                onOpenWorkerHelp = onOpenWorkerHelp,
                overviewFooter = overviewFooter,
            )
        }
        CloudflareSettingsPage.CUSTOM_SOCKS5 -> {
            CustomSocks5Settings(customProxies, onCustomProxiesChange, modifier)
        }
        CloudflareSettingsPage.WORKER_POOL -> {
            Column(modifier = modifier.fillMaxWidth()) {
                WorkerPoolSettingsScreen(
                    uiState = workerPoolUiState,
                    legacyWorkerDomainText = workerDomainText,
                    legacyWorkerEnabled = workerEnabled,
                    legacyWorkerTransport = workerTransport,
                    legacyWorkerNormalizeHint = workerNormalizeHint,
                    existingWorkerUrls = workerPoolWorkers.map { it.url },
                    workerDestinationMode = workerDestinationMode,
                    flowsealMediaFixEnabled = flowsealMediaFixEnabled,
                    flowsealMediaFixDcText = flowsealMediaFixDcText,
                    flowsealMediaFixIpText = flowsealMediaFixIpText,
                    flowsealDcOnlyEnabled = flowsealDcOnlyEnabled,
                    onFlowsealDcOnlyEnabledChange = onFlowsealDcOnlyEnabledChange,
                    onWorkerDestinationModeChange = onWorkerDestinationModeChange,
                    onFlowsealMediaFixEnabledChange = onFlowsealMediaFixEnabledChange,
                    onFlowsealMediaFixDcChange = onFlowsealMediaFixDcChange,
                    onFlowsealMediaFixIpChange = onFlowsealMediaFixIpChange,
                    onFlowsealDestinationSettingsBlur = onFlowsealDestinationSettingsBlur,
                    onScreenOpened = onWorkerPoolScreenOpened,
                    onPoolEnabledChange = onWorkerPoolEnabledChange,
                    onSelectionStrategyChange = onSelectionStrategyChange,
                    onSelectWorker = onSelectWorker,
                    onAddWorker = onAddWorker,
                    onUpdateWorker = onUpdateWorker,
                    onDeleteWorker = onDeleteWorker,
                    onSetWorkerEnabled = onSetWorkerEnabled,
                    onCheckWorker = onCheckWorker,
                    onCheckAllWorkers = onCheckAllWorkers,
                    onOpenDiagnostics = onOpenDiagnosticsFromWorkerPool,
                    onLegacyWorkerDomainChange = onWorkerDomainChange,
                    onLegacyWorkerDomainBlur = onWorkerDomainBlur,
                    onLegacyWorkerEnabledChange = onWorkerEnabledChange,
                    onLegacyWorkerTransportChange = onWorkerTransportChange,
                    onTestLegacyWorker = onTestWorker,
                    onOpenWorkerHelp = onOpenWorkerHelp,
                )
            }
        }
        CloudflareSettingsPage.PROXY_DOMAINS -> {
            Column(modifier = modifier.fillMaxWidth()) {
                CfProxyDomainsSettingsScreen(
                    summary = summary,
                    lastCheckAtMs = cfDomainLastCheckAtMs,
                    upstreamState = upstreamState,
                    manualCfDomainsText = manualCfDomainsText,
                    invalidManualCfDomains = invalidManualCfDomains,
                    autoUpdateEnabled = autoUpdateEnabled,
                    mirrorEnabled = mirrorEnabled,
                    mirrorUrl = mirrorUrl,
                    mirrorValidationError = mirrorValidationError,
                    isUpdateRunning = isUpdateRunning,
                    isProxyRunning = isProxyRunning,
                    isDiagRunning = isDiagRunning,
                    onManualCfDomainsChange = onManualCfDomainsChange,
                    cfProxyNoTls = cfProxyNoTls,
                    onCfProxyNoTlsChange = onCfProxyNoTlsChange,
                    onAutoUpdateChange = onAutoUpdateChange,
                    onMirrorEnabledChange = onMirrorEnabledChange,
                    onMirrorUrlChange = onMirrorUrlChange,
                    onTestCfDomains = onTestCfDomains,
                    onUpdateUpstream = onUpdateUpstream,
                    onResetCooldown = onResetCooldown,
                    onTestPrimarySource = onTestPrimarySource,
                    onTestMirrorSource = onTestMirrorSource,
                    onOpenDomainList = { onPageChange(CloudflareSettingsPage.DOMAIN_LIST) },
                )
            }
        }
        CloudflareSettingsPage.DOMAIN_LIST -> {
            Column(modifier = modifier.fillMaxWidth()) {
                CfDomainListScreen(rows = cfDomainRows)
            }
        }
        CloudflareSettingsPage.AWG_WARP_PROFILES -> {
            if (warpProfilesState != null) {
                AwgWarpProfilesPage(
                    state = warpProfilesState,
                    isProxyRunning = isProxyRunning,
                    onOpenDetails = { profileId ->
                        selectedAwgProfileId = profileId
                        onPageChange(CloudflareSettingsPage.AWG_WARP_PROFILE_DETAILS)
                    },
                    modifier = modifier,
                )
            }
        }
        CloudflareSettingsPage.AWG_WARP_CREATE -> {
            Column(modifier = modifier.fillMaxWidth()) {
                AwgWarpCreateProfilePage(
                    isProxyRunning = isProxyRunning,
                    onCreated = { profileId ->
                        selectedAwgProfileId = profileId
                        onPageChange(CloudflareSettingsPage.AWG_WARP_PROFILE_DETAILS)
                    },
                )
            }
        }
        CloudflareSettingsPage.AWG_WARP_PROFILE_DETAILS -> {
            Column(modifier = modifier.fillMaxWidth()) {
                val profileId = selectedAwgProfileId
                if (profileId == null) {
                    onPageChange(CloudflareSettingsPage.AWG_WARP_PROFILES)
                } else {
                    AwgWarpProfileDetailsPage(
                        profileId = profileId,
                        isProxyRunning = isProxyRunning,
                        onDeleted = {
                            selectedAwgProfileId = null
                            onPageChange(CloudflareSettingsPage.AWG_WARP_PROFILES)
                        },
                    )
                }
            }
        }
    }
}

/** Leaf layout deliberately receives display strings only, never endpoints or credentials. */
@Composable
internal fun CloudflareOverviewContent(
    domainsSummary: String,
    workerSummary: String,
    warpSummary: String,
    canCheck: Boolean,
    onOpenProxyDomains: () -> Unit,
    onOpenWorkerPool: () -> Unit,
    onOpenAwgWarp: () -> Unit,
    onTestCfDomains: () -> Unit,
    onOpenWorkerHelp: () -> Unit,
    modifier: Modifier = Modifier,
    overviewFooter: @Composable () -> Unit = {},
    customSummary: String = "",
    onOpenCustom: (() -> Unit)? = null,
) {
    val g = RegstarUiTokens.geometry
    Column(modifier = modifier.fillMaxWidth()) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = g.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = g.lg)) {
                SettingsNavigationRow(stringResource(R.string.audit_cloudflare_domains), domainsSummary, onOpenProxyDomains)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsNavigationRow(stringResource(R.string.audit_cloudflare_worker), workerSummary, onOpenWorkerPool)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsNavigationRow(stringResource(R.string.awg_warp_profiles_title), warpSummary, onOpenAwgWarp)
                onOpenCustom?.let { open ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavigationRow(stringResource(R.string.custom_socks5_title), customSummary, open)
                }
            }
        }

        SettingsSecondaryActionPair(
            firstLabel = stringResource(R.string.cf_domains_test),
            secondLabel = stringResource(R.string.cf_worker_help_link),
            onFirstClick = onTestCfDomains,
            onSecondClick = onOpenWorkerHelp,
            firstEnabled = canCheck,
            modifier = Modifier.padding(top = g.sm),
        )

        overviewFooter()
    }
}

@Composable
private fun CfSectionCard(
    titleRes: Int,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RegstarUiTokens.geometry.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(modifier = Modifier.padding(RegstarUiTokens.geometry.cardPadding)) {
            Text(
                stringResource(titleRes),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = RegstarUiTokens.geometry.sm).semantics { heading() },
            )
            content()
        }
    }
}

@Composable
private fun rememberCfDomainsSummary(
    rows: List<CfDomainHealth>,
    upstreamState: CfDomainUpstreamState,
    manualCfDomainsText: String,
): CfDomainsSummary {
    val nowMs = System.currentTimeMillis()
    return remember(rows, upstreamState.domains, manualCfDomainsText) {
        val manualCount = CfManualDomainList.parse(manualCfDomainsText).domains.size
        CfDomainsSummary(
            activeCount = rows.count { it.status(nowMs) != CfDomainStatus.COOLDOWN },
            cooldownCount = rows.count { it.status(nowMs) == CfDomainStatus.COOLDOWN },
            manualCount = manualCount,
            upstreamCount = upstreamState.domains.size,
            builtInCount = CfDomain.builtInDomains.size,
            totalRows = rows.size,
        )
    }
}

private fun formatCfTimestamp(context: android.content.Context, atMs: Long?): String {
    return atMs?.takeIf { it > 0 }?.let {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it))
    } ?: context.getString(R.string.cf_domains_unchecked)
}
