package com.amurcanov.tgwsproxy

import androidx.compose.ui.semantics.Role
import com.amurcanov.tgwsproxy.ui.theme.regstarTouchTarget
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
internal fun awgOverviewSummary(): String {
    val context = LocalContext.current
    val manager = remember(context) { AwgWarpProfileManager(context) }
    val profiles = remember(manager) { manager.listProfiles() }
    val selected = profiles.firstOrNull { it.selected }
    return if (profiles.isEmpty()) {
        stringResource(R.string.awg_warp_not_configured)
    } else {
        val status = selected?.let { awgHealthLabel(it.metadata.health) } ?: stringResource(R.string.awg_warp_not_selected)
        stringResource(R.string.cf_hub_warp_summary, profiles.size, status)
    }
}

internal data class AwgWarpProfilesUiState(
    val profiles: List<AwgWarpProfileSummary>,
    val importBusy: Boolean,
    val message: String?,
    val onImport: () -> Unit,
    val onSelect: (String) -> Unit,
)

@Composable
internal fun rememberAwgWarpProfilesUiState(isProxyRunning: Boolean): AwgWarpProfilesUiState {
    val context = LocalContext.current
    val manager = remember(context) { AwgWarpProfileManager(context) }
    val scope = rememberCoroutineScope()
    var profiles by remember { mutableStateOf(manager.listProfiles()) }
    var importBusy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        profiles = manager.listProfiles()
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !isProxyRunning && !importBusy) {
            importBusy = true
            scope.launch {
                val result = manager.importProfile(
                    uri = uri,
                    name = context.getString(R.string.awg_warp_imported_profile_name),
                )
                importBusy = false
                message = if (result.isSuccess) {
                    context.getString(R.string.awg_warp_import_success)
                } else {
                    context.getString(
                        R.string.awg_warp_import_failed,
                        supportSafeError(result.exceptionOrNull()),
                    )
                }
                refresh()
            }
        }
    }

    return AwgWarpProfilesUiState(
        profiles = profiles,
        importBusy = importBusy,
        message = message,
        onImport = { if (!isProxyRunning && !importBusy) importLauncher.launch(arrayOf("*/*")) },
        onSelect = { id ->
            if (!isProxyRunning && !importBusy) {
                message = manager.selectProfile(id).exceptionOrNull()?.let {
                    context.getString(R.string.awg_warp_select_failed, supportSafeError(it))
                }
                refresh()
            }
        },
    )
}

@Composable
internal fun AwgWarpProfilesPage(
    state: AwgWarpProfilesUiState,
    isProxyRunning: Boolean,
    onOpenDetails: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val g = RegstarUiTokens.geometry
    Column(modifier = modifier.fillMaxWidth()) {
        if (isProxyRunning) {
            Text(
                stringResource(R.string.awg_warp_action_locked),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = g.md),
            )
        }

        val selected = state.profiles.firstOrNull { it.selected }
        if (selected != null) {
            RouteCompactMetric(stringResource(R.string.awg_warp_state), awgHealthLabel(selected.metadata.health))
            Spacer(Modifier.height(g.sm))
        }
        AwgWarpProfilePicker(
            profiles = state.profiles.map { AwgWarpProfileChoice(it.metadata.id, it.metadata.name) },
            selectedId = selected?.metadata?.id,
            canEdit = !isProxyRunning && !state.importBusy,
            onSelect = state.onSelect,
        )

        state.message?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        Text(
            stringResource(R.string.awg_warp_saved_profiles),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = RegstarUiTokens.geometry.lg, bottom = RegstarUiTokens.geometry.sm).semantics { heading() },
        )
        if (state.profiles.isEmpty()) {
            RouteDetailNotice(stringResource(R.string.awg_warp_no_profiles))
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(g.xs)) {
                state.profiles.forEach { profile ->
                    AwgProfileRow(profile = profile, onClick = { onOpenDetails(profile.metadata.id) })
                }
            }
        }
        Spacer(Modifier.height(g.sectionGap))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            stringResource(R.string.awg_warp_registration_section_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = g.lg, bottom = g.sm).semantics { heading() },
        )
        WarpProvisioningWorkersCard(isProxyRunning = isProxyRunning)
    }
}

/** The picker accepts profile names and IDs only, never configuration or secret fields. */
internal data class AwgWarpProfileChoice(val id: String, val name: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AwgWarpProfilePicker(
    profiles: List<AwgWarpProfileChoice>,
    selectedId: String?,
    canEdit: Boolean,
    onSelect: (String) -> Unit,
) {
    val enabled = canEdit && profiles.isNotEmpty()
    val selected = profiles.firstOrNull { it.id == selectedId }
    var expanded by remember(enabled) { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded && enabled,
        onExpandedChange = { if (enabled) expanded = it },
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = selected?.name ?: stringResource(R.string.awg_warp_not_selected),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            enabled = enabled,
            label = { Text(stringResource(R.string.awg_warp_active_profile_picker)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && enabled) },
            shape = RegstarUiTokens.geometry.buttonShape,
            modifier = Modifier.menuAnchor()
                .fillMaxWidth()
                .heightIn(min = RegstarUiTokens.geometry.minInputHeight)
                .testTag("warp.profile.picker"),
        )
        SettingsPopupShape {
            ExposedDropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
                profiles.forEach { profile ->
                    val current = profile.id == selectedId
                    SettingsMenuChoice(label = profile.name, current = current) {
                        expanded = false
                        if (!current) onSelect(profile.id)
                    }
                }
            }
        }
    }
}

/** The root Scaffold measures both actions outside the scrolling settings body. */
@Composable
internal fun AwgWarpCreateProfileActions(
    isProxyRunning: Boolean,
    importBusy: Boolean,
    onImport: () -> Unit,
    onCreate: () -> Unit,
) {
    val g = RegstarUiTokens.geometry
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val style = RegstarUiTokens.type.tab
    val importLabel = stringResource(R.string.awg_warp_import_profile)
    val createLabel = stringResource(R.string.awg_warp_create_profile)
    val labels = listOf(importLabel, createLabel)
    val canImport = !isProxyRunning && !importBusy

    Surface(color = colors.background, contentColor = colors.onBackground) {
        Column(
            modifier = Modifier.fillMaxWidth().windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
            ).imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HorizontalDivider(color = colors.outlineVariant)
            BoxWithConstraints(
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()
                    .padding(horizontal = g.lg, vertical = g.md),
            ) {
                val horizontalPadding = with(density) { g.lg.roundToPx() }
                val gap = with(density) { g.sm.roundToPx() }
                val progressSpace = if (importBusy) with(density) { (18.dp + g.sm).roundToPx() } else 0
                val half = (constraints.maxWidth - gap).coerceAtLeast(0) / 2
                val minimumColumn = with(density) { (g.space64 * 2 + g.lg).roundToPx() }
                val row = constraints.hasBoundedWidth && density.fontScale < 1.3f && half >= minimumColumn &&
                    labels.withIndex().all { (index, label) ->
                        val labelWidth = measurer.measure(label, style = style, softWrap = false).size.width
                        labelWidth + 2 * horizontalPadding + 1 + (if (index == 0) progressSpace else 0) <= half
                    }
                val width = if (row) half else constraints.maxWidth
                val labelHeight = labels.withIndex().maxOf { (index, label) ->
                    val padding = 2 * horizontalPadding + if (index == 0) progressSpace else 0
                    val textConstraints = if (constraints.hasBoundedWidth) {
                        Constraints(maxWidth = (width - padding).coerceAtLeast(0))
                    } else {
                        Constraints()
                    }
                    measurer.measure(label, style = style, constraints = textConstraints).size.height
                }
                val height = maxOf(56.dp, with(density) { labelHeight.toDp() } + g.sm * 2)
                val padding = PaddingValues(horizontal = g.lg, vertical = g.sm)
                val importButton: @Composable (Modifier) -> Unit = { modifier ->
                    OutlinedButton(
                        onClick = onImport,
                        enabled = canImport,
                        border = BorderStroke(g.stroke, if (canImport) colors.outline else colors.outlineVariant),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSurface),
                        contentPadding = padding,
                        shape = g.buttonShape,
                        modifier = modifier.heightIn(min = height),
                    ) {
                        if (importBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.size(g.sm))
                        }
                        Text(importLabel, style = style, textAlign = TextAlign.Center)
                    }
                }
                val createButton: @Composable (Modifier) -> Unit = { modifier ->
                    Button(
                        onClick = onCreate,
                        enabled = !isProxyRunning,
                        contentPadding = padding,
                        shape = g.buttonShape,
                        modifier = modifier.heightIn(min = height),
                    ) {
                        Text(createLabel, style = style, textAlign = TextAlign.Center)
                    }
                }
                if (row) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(g.sm)) {
                        importButton(Modifier.weight(1f))
                        createButton(Modifier.weight(1f))
                    }
                } else {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(g.sm)) {
                        importButton(Modifier.fillMaxWidth())
                        createButton(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
fun AwgWarpCreateProfilePage(
    isProxyRunning: Boolean,
    onCreated: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val manager = remember(context) { AwgWarpProfileManager(context) }
    val scope = rememberCoroutineScope()
    var profileName by remember(manager) { mutableStateOf(manager.suggestedGeneratedProfileName()) }
    var stage by remember { mutableStateOf<WarpProvisioningStage?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var createdId by remember { mutableStateOf<String?>(null) }
    var createdIsSelected by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { job?.cancel() }
    }

    fun start() {
        if (isProxyRunning || job?.isActive == true) return
        error = null
        createdId = null
        job = scope.launch {
            try {
                val result = manager.provisionProfile(profileName) { stage = it }
                if (result.isSuccess) {
                    val id = result.getOrThrow().id
                    createdIsSelected = manager.selectedProfileId() == id
                    createdId = id
                    stage = null
                } else {
                    error = context.getString(
                        R.string.awg_warp_create_failed,
                        supportSafeError(result.exceptionOrNull()),
                    )
                    stage = null
                }
            } catch (_: CancellationException) {
                stage = null
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Card(
            modifier = modifier.fillMaxWidth(),
            shape = RegstarUiTokens.geometry.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
        ) {
            Column(modifier = Modifier.padding(RegstarUiTokens.geometry.cardPadding)) {
                Text(
                    stringResource(R.string.awg_warp_provider_consumer),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    stringResource(R.string.awg_warp_provider_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = RegstarUiTokens.geometry.sm),
                )
            }
        }
        OutlinedTextField(
            shape = RegstarUiTokens.geometry.buttonShape,
            value = profileName,
            onValueChange = { profileName = it.take(64) },
            label = { Text(stringResource(R.string.awg_warp_profile_name)) },
            enabled = !isProxyRunning && job?.isActive != true,
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
        Text(
            stringResource(R.string.awg_warp_create_safety_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 10.dp),
        )

        if (stage == null && createdId == null) {
            Button(
                onClick = ::start,
                enabled = !isProxyRunning && profileName.isNotBlank(),
                modifier = Modifier.fillMaxWidth().regstarTouchTarget(),
                shape = RegstarUiTokens.geometry.buttonShape,
            ) {
                Text(stringResource(R.string.awg_warp_create_automatically))
            }
        }

        if (stage != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RegstarUiTokens.geometry.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            ) {
                Column(modifier = Modifier.padding(RegstarUiTokens.geometry.cardPadding)) {
                    WarpProvisioningStage.entries.forEach { item ->
                        val currentIndex = WarpProvisioningStage.entries.indexOf(stage)
                        val itemIndex = WarpProvisioningStage.entries.indexOf(item)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                when {
                                    itemIndex < currentIndex -> "✓"
                                    item == stage -> "•"
                                    else -> "○"
                                },
                                modifier = Modifier.padding(end = 10.dp),
                                color = if (itemIndex <= currentIndex) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Text(
                                awgStageLabel(item),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (item == stage) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    TextButton(
                        shape = RegstarUiTokens.geometry.buttonShape,
                        onClick = { job?.cancel() },
                        modifier = Modifier.fillMaxWidth().regstarTouchTarget(),
                    ) {
                        Text(stringResource(R.string.awg_warp_cancel))
                    }
                }
            }
        }

        error?.let {
            RouteDetailNotice(
                it, modifier = Modifier.padding(top = RegstarUiTokens.geometry.sm),
                error = true, announce = true,
            )
        }

        createdId?.let { id ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RegstarUiTokens.geometry.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            ) {
                Column(modifier = Modifier.padding(RegstarUiTokens.geometry.cardPadding)) {
                    Text(
                        stringResource(R.string.awg_warp_profile_created),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (createdIsSelected) {
                        Text(
                            stringResource(R.string.awg_warp_selected_badge),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(top = RegstarUiTokens.geometry.sm),
                        )
                    } else {
                        FilledTonalButton(
                            shape = RegstarUiTokens.geometry.buttonShape,
                            onClick = {
                                manager.selectProfile(id).fold(
                                    onSuccess = { onCreated(id) },
                                    onFailure = {
                                        error = context.getString(R.string.awg_warp_select_failed, supportSafeError(it))
                                    },
                                )
                            },
                            enabled = !isProxyRunning,
                            modifier = Modifier.fillMaxWidth().padding(top = RegstarUiTokens.geometry.sm).regstarTouchTarget(),
                        ) {
                            Text(stringResource(R.string.awg_warp_use_profile))
                        }
                    }
                    TextButton(
                        shape = RegstarUiTokens.geometry.buttonShape,
                        onClick = { onCreated(id) },
                        modifier = Modifier.fillMaxWidth().regstarTouchTarget(),
                    ) {
                        Text(stringResource(R.string.awg_warp_open_details))
                    }
                }
            }
        }
    }
}

@Composable
fun AwgWarpProfileDetailsPage(
    profileId: String,
    isProxyRunning: Boolean,
    onDeleted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val manager = remember(context) { AwgWarpProfileManager(context) }
    val scope = rememberCoroutineScope()
    var summary by remember { mutableStateOf(manager.listProfiles().firstOrNull { it.metadata.id == profileId }) }
    var details by remember { mutableStateOf(manager.loadDetails(profileId).getOrNull()) }
    var revealSecret by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    fun refresh() {
        summary = manager.listProfiles().firstOrNull { it.metadata.id == profileId }
        details = manager.loadDetails(profileId).getOrNull()
    }

    val profile = summary
    val config = details
    if (profile == null || config == null) {
        RouteDetailNotice(stringResource(R.string.awg_warp_status_config_error), error = true)
        return
    }

    if (showDeleteConfirm) {
        RouteDetailDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.awg_warp_delete_confirm_title), style = MaterialTheme.typography.titleLarge) },
            text = { Text(stringResource(R.string.awg_warp_delete_confirm_text)) },
            confirmButton = {
                TextButton(modifier = Modifier.regstarTouchTarget(), shape = RegstarUiTokens.geometry.buttonShape, onClick = {
                    showDeleteConfirm = false
                    val result = manager.deleteProfile(profileId)
                    if (result.isSuccess) onDeleted()
                    else message = context.getString(
                        R.string.awg_warp_delete_failed,
                        supportSafeError(result.exceptionOrNull()),
                    )
                }) {
                    Text(stringResource(R.string.awg_warp_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(modifier = Modifier.regstarTouchTarget(), shape = RegstarUiTokens.geometry.buttonShape, onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.awg_warp_cancel))
                }
            },
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (isProxyRunning) {
            Text(
                stringResource(R.string.awg_warp_action_locked),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RegstarUiTokens.geometry.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
        ) {
            Column(modifier = Modifier.padding(RegstarUiTokens.geometry.cardPadding)) {
                Text(
                    profile.metadata.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                if (profile.selected) {
                    Text(
                        stringResource(R.string.awg_warp_selected_badge),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                RouteCompactMetric(stringResource(R.string.awg_warp_source), awgSourceLabel(profile.metadata.source))
                RouteCompactMetric(stringResource(R.string.awg_warp_state), awgHealthLabel(profile.metadata.health))
                RouteCompactMetric(
                    stringResource(R.string.awg_warp_created),
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                        .format(Date(profile.metadata.createdAtMs)),
                )
                profile.metadata.lastCheckedAtMs?.let {
                    RouteCompactMetric(
                        stringResource(R.string.awg_warp_last_checked_never),
                        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it)),
                    )
                }
                FilledTonalButton(
                    shape = RegstarUiTokens.geometry.buttonShape,
                    onClick = {
                        val result = manager.selectProfile(profileId)
                        message = result.exceptionOrNull()?.let {
                            context.getString(R.string.awg_warp_select_failed, supportSafeError(it))
                        }
                        refresh()
                    },
                    enabled = !isProxyRunning && !checking && !profile.selected,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).regstarTouchTarget(),
                ) {
                    Text(
                        if (profile.selected) stringResource(R.string.awg_warp_selected_badge)
                        else stringResource(R.string.awg_warp_use_profile),
                    )
                }
                OutlinedButton(
                    shape = RegstarUiTokens.geometry.buttonShape,
                    onClick = {
                        checking = true
                        message = null
                        scope.launch {
                            val result = manager.checkProfile(profileId)
                            checking = false
                            message = result.exceptionOrNull()?.let {
                                context.getString(R.string.awg_warp_check_failed, supportSafeError(it))
                            }
                            refresh()
                        }
                    },
                    enabled = !isProxyRunning && !checking,
                    modifier = Modifier.fillMaxWidth().padding(top = RegstarUiTokens.geometry.sm).regstarTouchTarget(),
                ) {
                    if (checking) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.size(8.dp))
                    }
                    Text(stringResource(R.string.awg_warp_check_profile))
                }
                AwgWarpProfileEditor(
                    profileId = profileId,
                    isProxyRunning = isProxyRunning,
                    onSaved = {
                        revealSecret = false
                        refresh()
                    },
                    modifier = Modifier.padding(top = RegstarUiTokens.geometry.sm),
                )
            }
        }

        AwgDetailsSection(stringResource(R.string.awg_warp_interface_title)) {
            val ipv4 = config.addresses.firstOrNull { !it.contains(':') }
            val ipv6 = config.addresses.firstOrNull { it.contains(':') }
            RouteCompactMetric(stringResource(R.string.awg_warp_address_ipv4), ipv4 ?: stringResource(R.string.awg_warp_value_unset))
            RouteCompactMetric(stringResource(R.string.awg_warp_address_ipv6), ipv6 ?: stringResource(R.string.awg_warp_value_unset))
            RouteCompactMetric(stringResource(R.string.awg_warp_mtu), config.mtu.toString())
            profile.metadata.localPublicKey?.let {
                RouteCompactMetric(stringResource(R.string.awg_warp_public_key), it)
            }
            RoutePanelDisclosure(stringResource(R.string.awg_warp_awg_parameters)) {
                listOf("Jc", "Jmin", "Jmax", "S1", "S2", "S3", "S4", "H1", "H2", "H3", "H4", "I1", "I2", "I3", "I4", "I5")
                    .forEach { key -> RouteCompactMetric(key, config.deviceOptions[key] ?: stringResource(R.string.awg_warp_value_unset)) }
            }
        }

        AwgDetailsSection(stringResource(R.string.awg_warp_peer_title)) {
            RouteCompactMetric(stringResource(R.string.awg_warp_endpoint), config.peer.endpoint)
            RouteCompactMetric(stringResource(R.string.awg_warp_public_key), config.peer.publicKey)
            RouteCompactMetric(stringResource(R.string.awg_warp_allowed_ips), config.peer.allowedIps.joinToString(", "))
            RouteCompactMetric(
                stringResource(R.string.awg_warp_keepalive),
                config.peer.persistentKeepalive?.toString() ?: stringResource(R.string.awg_warp_value_unset),
            )
        }

        AwgDetailsSection(stringResource(R.string.awg_warp_secret_title)) {
            Text(
                stringResource(R.string.awg_warp_private_key),
                style = MaterialTheme.typography.labelLarge,
            )
            Column(
                Modifier.fillMaxWidth().padding(top = RegstarUiTokens.geometry.sm),
                verticalArrangement = Arrangement.spacedBy(RegstarUiTokens.geometry.xs),
            ) {
                Text(
                    if (revealSecret) config.privateKey else stringResource(R.string.awg_warp_secret_hidden),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    modifier = Modifier.regstarTouchTarget(),
                    shape = RegstarUiTokens.geometry.buttonShape,
                    onClick = { revealSecret = !revealSecret },
                ) {
                    Text(
                        if (revealSecret) stringResource(R.string.awg_warp_hide_secret)
                        else stringResource(R.string.awg_warp_show_secret),
                    )
                }
            }
            Text(
                stringResource(R.string.awg_warp_secret_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        message?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        TextButton(
            shape = RegstarUiTokens.geometry.buttonShape,
            onClick = { showDeleteConfirm = true },
            enabled = !isProxyRunning && !checking,
            modifier = Modifier.fillMaxWidth().regstarTouchTarget(),
        ) {
            Text(
                stringResource(R.string.awg_warp_delete_profile),
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun WarpProvisioningWorkersCard(
    isProxyRunning: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val repository = remember(context) { WarpProvisioningBootstrapSettingsRepository(context) }
    val healthChecker = remember { WarpProvisioningWorkerHealthChecker() }
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf(repository.load()) }
    var newWorkerUrl by remember { mutableStateOf("") }
    var checkingWorkerId by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        settings = repository.load()
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RegstarUiTokens.geometry.shapes.large,
        border = BorderStroke(RegstarUiTokens.geometry.stroke, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(modifier = Modifier.padding(horizontal = RegstarUiTokens.geometry.md, vertical = RegstarUiTokens.geometry.xs)) {
            RoutePanelDisclosure(stringResource(R.string.warp_bootstrap_settings_title)) {
                Text(
                    stringResource(R.string.warp_bootstrap_settings_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                )

                SettingsToggleLine(
                    compactTrack = true,
                    label = stringResource(R.string.warp_bootstrap_builtin_toggle),
                    hint = stringResource(R.string.warp_bootstrap_builtin_hint),
                    checked = settings.useBuiltInWorkers,
                    onCheckedChange = { enabled ->
                        repository.setUseBuiltInWorkers(enabled)
                        refresh()
                    },
                    enabled = !isProxyRunning,
                )

                Text(
                    stringResource(
                        R.string.warp_bootstrap_custom_workers_count,
                        settings.customWorkers.size,
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 16.dp, bottom = 6.dp),
                )
                OutlinedTextField(
                    shape = RegstarUiTokens.geometry.buttonShape,
                    value = newWorkerUrl,
                    onValueChange = { newWorkerUrl = it.take(512) },
                    label = { Text(stringResource(R.string.warp_bootstrap_worker_url)) },
                    placeholder = { Text(stringResource(R.string.warp_bootstrap_worker_url_hint)) },
                    enabled = !isProxyRunning,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FilledTonalButton(
                    shape = RegstarUiTokens.geometry.buttonShape,
                    onClick = {
                        message = runCatching {
                            repository.addCustomWorker(newWorkerUrl)
                        }.fold(
                            onSuccess = {
                                newWorkerUrl = ""
                                refresh()
                                context.getString(R.string.warp_bootstrap_worker_added)
                            },
                            onFailure = {
                                context.getString(
                                    R.string.warp_bootstrap_worker_action_failed,
                                    supportSafeError(it),
                                )
                            },
                        )
                    },
                    enabled = !isProxyRunning && newWorkerUrl.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().padding(top = RegstarUiTokens.geometry.sm).regstarTouchTarget(),
                ) {
                    Text(stringResource(R.string.warp_bootstrap_add_worker))
                }

                settings.customWorkers.forEach { worker ->
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        shape = RegstarUiTokens.geometry.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                        ),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                worker.url,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                provisioningWorkerHealthLabel(worker.lastHealthStatus),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 3.dp),
                            )
                            worker.lastCheckedAtMs?.let { checkedAt ->
                                Text(
                                    stringResource(
                                        R.string.warp_bootstrap_worker_last_checked,
                                        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                            .format(Date(checkedAt)),
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            worker.lastErrorCode?.let { code ->
                                Text(
                                    stringResource(R.string.warp_bootstrap_worker_last_error, code),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                SettingsToggleLine(
                                    compactTrack = true,
                                    label = if (worker.enabled) {
                                        stringResource(R.string.warp_bootstrap_worker_enabled)
                                    } else {
                                        stringResource(R.string.warp_bootstrap_worker_disabled)
                                    },
                                    checked = worker.enabled,
                                    onCheckedChange = { enabled ->
                                        repository.setCustomWorkerEnabled(worker.id, enabled)
                                        refresh()
                                    },
                                    enabled = !isProxyRunning,
                                )
                                TextButton(
                                    shape = RegstarUiTokens.geometry.buttonShape,
                                    onClick = {
                                        checkingWorkerId = worker.id
                                        message = null
                                        scope.launch {
                                            val result = healthChecker.check(worker.url)
                                            repository.updateHealth(worker.id, result)
                                            checkingWorkerId = null
                                            message = if (result.ok) {
                                                context.getString(R.string.warp_bootstrap_worker_check_ok)
                                            } else {
                                                context.getString(
                                                    R.string.warp_bootstrap_worker_action_failed,
                                                    result.errorCode ?: "health_failed",
                                                )
                                            }
                                            refresh()
                                        }
                                    },
                                    enabled = checkingWorkerId == null,
                                    modifier = Modifier.fillMaxWidth().regstarTouchTarget(),
                                ) {
                                    Text(
                                        if (checkingWorkerId == worker.id) {
                                            stringResource(R.string.warp_bootstrap_worker_checking)
                                        } else {
                                            stringResource(R.string.warp_bootstrap_worker_check)
                                        },
                                    )
                                }
                                TextButton(
                                    shape = RegstarUiTokens.geometry.buttonShape,
                                    onClick = {
                                        repository.deleteCustomWorker(worker.id)
                                        refresh()
                                    },
                                    enabled = !isProxyRunning && checkingWorkerId != worker.id,
                                    modifier = Modifier.fillMaxWidth().regstarTouchTarget(),
                                ) {
                                    Text(stringResource(R.string.warp_bootstrap_worker_delete))
                                }
                            }
                        }
                    }
                }

                message?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun provisioningWorkerHealthLabel(status: ProvisioningWorkerHealthStatus): String = when (status) {
    ProvisioningWorkerHealthStatus.UNCHECKED -> stringResource(R.string.warp_bootstrap_worker_status_unchecked)
    ProvisioningWorkerHealthStatus.HEALTHY -> stringResource(R.string.warp_bootstrap_worker_status_healthy)
    ProvisioningWorkerHealthStatus.FAILED -> stringResource(R.string.warp_bootstrap_worker_status_failed)
}

@Composable
private fun AwgProfileRow(
    profile: AwgWarpProfileSummary,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().regstarTouchTarget().clickable(onClick = onClick, role = Role.Button),
        shape = RegstarUiTokens.geometry.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = RegstarUiTokens.geometry.md, vertical = RegstarUiTokens.geometry.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    profile.metadata.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (profile.selected) {
                    Text(
                        stringResource(R.string.awg_warp_selected_badge),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
                Text(
                    stringResource(R.string.awg_profile_source_and_health, awgSourceLabel(profile.metadata.source), awgHealthLabel(profile.metadata.health)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                profile.endpoint?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AwgDetailsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = RegstarUiTokens.geometry.lg, bottom = RegstarUiTokens.geometry.sm).semantics { heading() },
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RegstarUiTokens.geometry.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(modifier = Modifier.padding(RegstarUiTokens.geometry.cardPadding)) { content() }
    }
}

@Composable
private fun AwgMetricLine(label: String, value: String) {
    SettingsLabelValue(label, value)
}

@Composable
private fun awgSourceLabel(source: AwgWarpProfileSource): String = when (source) {
    AwgWarpProfileSource.CONSUMER_WARP -> stringResource(R.string.awg_warp_source_consumer)
    AwgWarpProfileSource.IMPORTED -> stringResource(R.string.awg_warp_source_imported)
}

@Composable
private fun awgHealthLabel(health: AwgWarpProfileHealth): String = when (health) {
    AwgWarpProfileHealth.NOT_CHECKED -> stringResource(R.string.awg_warp_status_not_checked)
    AwgWarpProfileHealth.WORKING -> stringResource(R.string.awg_warp_status_working)
    AwgWarpProfileHealth.CONFIG_ERROR -> stringResource(R.string.awg_warp_status_config_error)
    AwgWarpProfileHealth.NO_HANDSHAKE -> stringResource(R.string.awg_warp_status_no_handshake)
    AwgWarpProfileHealth.NETWORK_ERROR -> stringResource(R.string.awg_warp_status_network_error)
}

@Composable
private fun awgStageLabel(stage: WarpProvisioningStage): String = when (stage) {
    WarpProvisioningStage.PREPARING_KEYS -> stringResource(R.string.awg_warp_stage_preparing_keys)
    WarpProvisioningStage.REGISTERING_WARP -> stringResource(R.string.awg_warp_stage_registering)
    WarpProvisioningStage.FETCHING_PARAMETERS -> stringResource(R.string.awg_warp_stage_fetching)
    WarpProvisioningStage.BUILDING_PROFILE -> stringResource(R.string.awg_warp_stage_building)
    WarpProvisioningStage.VALIDATING_CONFIG -> stringResource(R.string.awg_warp_stage_validating)
    WarpProvisioningStage.CHECKING_CONNECTION -> stringResource(R.string.awg_warp_stage_connection)
    WarpProvisioningStage.SAVING -> stringResource(R.string.awg_warp_stage_saving)
}

private fun supportSafeError(throwable: Throwable?): String {
    val provisioning = generateSequence(throwable) { it.cause }
        .take(8)
        .filterIsInstance<WarpProvisioningException>()
        .firstOrNull()
    if (provisioning != null) return provisioning.code

    val safeMessage = throwable?.message?.takeIf { it.matches(Regex("[a-zA-Z0-9_.-]{1,80}")) }
    if (safeMessage != null) return safeMessage
    val safeClass = throwable?.javaClass?.simpleName?.takeIf { it.matches(Regex("[a-zA-Z0-9_.-]{1,80}")) }
    return safeClass?.let { "unexpected_$it" } ?: "unknown_error"
}
