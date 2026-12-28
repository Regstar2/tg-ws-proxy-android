package com.amurcanov.tgwsproxy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
internal fun CustomSocks5Settings(
    records: List<CustomSocks5Proxy>,
    onChange: (List<CustomSocks5Proxy>) -> CustomSocks5Error?,
    modifier: Modifier = Modifier,
) {
    val g = RegstarUiTokens.geometry
    var showEditor by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<CustomSocks5Error?>(null) }
    // The parent provides a finite viewport and has already consumed system bars.
    // Only the records scroll; the primary CTA remains below them.
    Column(modifier.fillMaxSize().imePadding().testTag("customSocks5.screen"),
        verticalArrangement = Arrangement.spacedBy(g.sm)) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .testTag("customSocks5.list"),
            verticalArrangement = Arrangement.spacedBy(g.sm),
        ) {
            Text(stringResource(R.string.custom_socks5_intro), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (records.size >= CustomSocks5Validation.MAX_PROXIES) {
                Text(stringResource(R.string.custom_socks5_error_limit), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (records.isEmpty()) {
                Text(stringResource(R.string.custom_socks5_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            records.forEach { proxy ->
                Card(
                    modifier = Modifier.fillMaxWidth().testTag("customSocks5.row.${proxy.id}"),
                    shape = g.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(Modifier.padding(g.cardPadding), verticalArrangement = Arrangement.spacedBy(g.sm)) {
                        Text(proxy.name, style = MaterialTheme.typography.titleMedium)
                        Text(proxy.endpoint, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            val label = stringResource(R.string.custom_socks5_visible)
                            Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = proxy.visible,
                                onCheckedChange = { visible ->
                                    error = onChange(records.map { if (it.id == proxy.id) it.copy(visible = visible) else it })
                                },
                                modifier = Modifier.heightIn(min = g.minTouch)
                                    .semantics { contentDescription = label }
                                    .testTag("customSocks5.visible.${proxy.id}"),
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { error = null; editingId = proxy.id; showEditor = true },
                                modifier = Modifier.heightIn(min = g.minTouch).testTag("customSocks5.edit.${proxy.id}")) {
                                Text(stringResource(R.string.custom_socks5_edit))
                            }
                            TextButton(onClick = { error = null; deleteId = proxy.id },
                                modifier = Modifier.heightIn(min = g.minTouch).testTag("customSocks5.delete.${proxy.id}")) {
                                Text(stringResource(R.string.custom_socks5_delete))
                            }
                        }
                    }
                }
            }
        }
        error?.let {
            Text(stringResource(it.messageRes()), color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("customSocks5.error"))
        }
        Button(
            onClick = { error = null; editingId = null; showEditor = true },
            enabled = records.size < CustomSocks5Validation.MAX_PROXIES,
            modifier = Modifier.fillMaxWidth().heightIn(min = g.minTouch).testTag("customSocks5.add"),
            shape = g.buttonShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) { Text(stringResource(R.string.custom_socks5_add)) }
    }

    if (showEditor) {
        val existing = records.firstOrNull { it.id == editingId }
        CustomSocks5EditDialog(existing = existing, onDismiss = { showEditor = false }) { record ->
            val next = if (editingId == null) records + record else
                records.map { if (it.id == record.id) record else it }
            onChange(next).also { if (it == null) showEditor = false }
        }
    }
    records.firstOrNull { it.id == deleteId }?.let { record ->
        AlertDialog(
            onDismissRequest = { deleteId = null },
            title = { Text(stringResource(R.string.custom_socks5_delete_title)) },
            text = { Text(stringResource(R.string.custom_socks5_delete_text, record.name)) },
            confirmButton = {
                TextButton(onClick = {
                    error = onChange(records.filterNot { it.id == record.id })
                    deleteId = null
                }) { Text(stringResource(R.string.custom_socks5_delete)) }
            },
            dismissButton = { TextButton(onClick = { deleteId = null }) { Text(stringResource(R.string.custom_socks5_cancel)) } },
        )
    }
}

@Composable
private fun CustomSocks5EditDialog(
    existing: CustomSocks5Proxy?,
    onDismiss: () -> Unit,
    onSave: (CustomSocks5Proxy) -> CustomSocks5Error?,
) {
    val g = RegstarUiTokens.geometry
    val id = rememberSaveable(existing?.id) { existing?.id ?: UUID.randomUUID().toString() }
    var name by rememberSaveable(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var host by rememberSaveable(existing?.id) { mutableStateOf(existing?.host.orEmpty()) }
    var port by rememberSaveable(existing?.id) { mutableStateOf(existing?.port?.toString() ?: "1080") }
    var visible by rememberSaveable(existing?.id) { mutableStateOf(existing?.visible ?: true) }
    var authenticated by rememberSaveable(existing?.id) { mutableStateOf(existing?.authRef != null) }
    // Never place credentials in the Activity saved-state Bundle.
    var user by remember(existing?.id, existing?.authRef) { mutableStateOf("") }
    var savedUser by remember(existing?.id, existing?.authRef) { mutableStateOf<String?>(null) }
    var loadingCredentials by remember(existing?.id, existing?.authRef) { mutableStateOf(existing?.authRef != null) }
    var password by remember(existing?.id) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val vault = remember(context) { Socks5CredentialVault(context) }
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<CustomSocks5Error?>(null) }
    LaunchedEffect(existing?.id, existing?.authRef) {
        val saved = existing?.takeIf { it.authRef != null } ?: return@LaunchedEffect
        val username = withContext(Dispatchers.IO) {
            try { vault.readUsername(saved) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { null }
        }
        savedUser = username
        user = username.orEmpty()
        loadingCredentials = false
    }
    val sameLoginAndEndpoint = savedUser != null && user == savedUser &&
        existing?.host == host && existing?.port == port.toIntOrNull()
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(if (existing == null) R.string.custom_socks5_add else R.string.custom_socks5_edit)) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(g.sm)) {
                OutlinedTextField(value = name, onValueChange = { name = it.take(60); error = null },
                    label = { Text(stringResource(R.string.custom_socks5_name)) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("customSocks5.name"))
                OutlinedTextField(value = host, onValueChange = { host = it.take(255); error = null },
                    label = { Text(stringResource(R.string.custom_socks5_host)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth().testTag("customSocks5.host"))
                OutlinedTextField(value = port, onValueChange = { port = it.take(5); error = null },
                    label = { Text(stringResource(R.string.custom_socks5_port)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("customSocks5.port"))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val label = stringResource(R.string.custom_socks5_auth)
                    Text(label, Modifier.weight(1f))
                    Switch(checked = authenticated, enabled = !loadingCredentials && !busy, onCheckedChange = {
                        authenticated = it; user = if (it) savedUser.orEmpty() else ""; password = ""; error = null
                    }, modifier = Modifier.semantics { contentDescription = label }.testTag("customSocks5.auth"))
                }
                if (authenticated) {
                    if (existing?.authRef != null && !loadingCredentials && savedUser == null) {
                        Text(stringResource(R.string.custom_socks5_auth_unavailable),
                            style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(user, { user = it; error = null }, singleLine = true,
                        enabled = !loadingCredentials && !busy,
                        label = { Text(stringResource(R.string.custom_socks5_user)) },
                        keyboardOptions = KeyboardOptions(autoCorrect = false),
                        modifier = Modifier.fillMaxWidth().testTag("customSocks5.user"))
                    OutlinedTextField(password, { password = it; error = null }, singleLine = true,
                        enabled = !loadingCredentials && !busy,
                        label = { Text(stringResource(R.string.custom_socks5_password)) },
                        supportingText = if (password.isEmpty() && savedUser != null) {
                            { Text(stringResource(if (sameLoginAndEndpoint) R.string.custom_socks5_password_saved
                                else R.string.custom_socks5_password_reenter)) }
                        } else null,
                        keyboardOptions = KeyboardOptions(autoCorrect = false, keyboardType = KeyboardType.Password),
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().testTag("customSocks5.password"))
                    Text(stringResource(R.string.custom_socks5_auth_warning), style = MaterialTheme.typography.bodySmall)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val label = stringResource(R.string.custom_socks5_visible)
                    Text(label, Modifier.weight(1f))
                    Switch(checked = visible, onCheckedChange = { visible = it; error = null },
                        modifier = Modifier.semantics { contentDescription = label })
                }
                error?.let { Text(stringResource(it.messageRes()), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && !loadingCredentials, onClick = {
                val (record, problem) = CustomSocks5Validation.create(id, name, host, port, visible)
                if (record == null) { error = problem; return@TextButton }
                if (!authenticated) { error = onSave(record); return@TextButton }
                if (Socks5Auth.canReuseSavedPair(existing, record, savedUser, user, password)) {
                    error = onSave(record.copy(authRef = requireNotNull(existing?.authRef))); return@TextButton
                }
                val packet = Socks5Auth.packet(user, password)
                if (packet == null) { error = CustomSocks5Error.CREDENTIALS; return@TextButton }
                busy = true
                scope.launch {
                    var pending: String? = null
                    try {
                        withContext(Dispatchers.IO) { pending = vault.put(record, packet) }
                        error = onSave(record.copy(authRef = requireNotNull(pending)))
                        if (error == null) pending = null
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { error = CustomSocks5Error.STORAGE }
                    finally { packet.fill(0); pending?.let(vault::remove); busy = false }
                }
            }, modifier = Modifier.testTag("customSocks5.save")) {
                Text(stringResource(R.string.custom_socks5_save))
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(R.string.custom_socks5_cancel)) } },
    )
}

private fun CustomSocks5Error.messageRes(): Int = when (this) {
    CustomSocks5Error.CREDENTIALS -> R.string.custom_socks5_error_credentials
    CustomSocks5Error.STORAGE -> R.string.custom_socks5_error_storage
    CustomSocks5Error.NAME -> R.string.custom_socks5_error_name
    CustomSocks5Error.HOST -> R.string.custom_socks5_error_host
    CustomSocks5Error.PORT -> R.string.custom_socks5_error_port
    CustomSocks5Error.DUPLICATE -> R.string.custom_socks5_error_duplicate
    CustomSocks5Error.LIMIT -> R.string.custom_socks5_error_limit
    CustomSocks5Error.LAST_ACTIVE_ROUTE -> R.string.custom_socks5_error_last_active
}
