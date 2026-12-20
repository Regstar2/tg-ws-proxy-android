package com.amurcanov.tgwsproxy

import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProxyFrontendSettingsSection(
    frontendType: LocalProxyFrontendType,
    mtProtoConfig: MtProtoProxyConfig,
    mtProtoUiStatus: MtProtoUiStatus,
    portText: String,
    onPortChange: (String) -> Unit,
    controlsEnabled: Boolean,
    onFrontendTypeChange: (LocalProxyFrontendType) -> Unit,
    onMtProtoFakeTlsDomainChange: (String) -> Unit,
    onMtProtoFakeTlsPassthroughChange: (Boolean) -> Unit,
    onRegenerateSecret: () -> Unit,
    onCopyTelegramLink: () -> Unit,
    onShareTelegramLink: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsSectionCard(
        titleRes = R.string.proxy_frontend_mode_label,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SettingsChoiceLine(
                selected = frontendType == LocalProxyFrontendType.SOCKS5,
                label = stringResource(R.string.proxy_frontend_socks5_title),
                hint = stringResource(R.string.proxy_frontend_socks5_subtitle),
                enabled = controlsEnabled,
                onClick = { onFrontendTypeChange(LocalProxyFrontendType.SOCKS5) },
            )
            SettingsChoiceLine(
                selected = frontendType == LocalProxyFrontendType.MTPROTO_EXPERIMENTAL,
                label = stringResource(R.string.proxy_frontend_mtproto_title),
                hint = stringResource(R.string.proxy_frontend_mtproto_subtitle),
                enabled = controlsEnabled,
                onClick = { onFrontendTypeChange(LocalProxyFrontendType.MTPROTO_EXPERIMENTAL) },
            )
        }

        LocalProxyEndpointFields(
            host = if (frontendType == LocalProxyFrontendType.SOCKS5) DEFAULT_LOCAL_PROXY_HOST else mtProtoConfig.host,
            port = portText,
            portEnabled = controlsEnabled,
            onPortChange = onPortChange,
        )

        if (frontendType == LocalProxyFrontendType.MTPROTO_EXPERIMENTAL) {
            MtProtoFrontendDetails(
                config = mtProtoConfig,
                status = mtProtoUiStatus,
                controlsEnabled = controlsEnabled,
                onFakeTlsDomainChange = onMtProtoFakeTlsDomainChange,
                onFakeTlsPassthroughChange = onMtProtoFakeTlsPassthroughChange,
                onRegenerateSecret = onRegenerateSecret,
                onCopyTelegramLink = onCopyTelegramLink,
                onShareTelegramLink = onShareTelegramLink,
            )
        }
    }
}

@Composable
private fun LocalProxyEndpointFields(
    host: String,
    port: String,
    portEnabled: Boolean,
    onPortChange: (String) -> Unit,
) {
    val g = RegstarUiTokens.geometry
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = g.md),
        verticalArrangement = Arrangement.spacedBy(g.sm),
    ) {
        OutlinedTextField(
            value = host, onValueChange = {}, readOnly = true, enabled = false,
            label = { Text(stringResource(R.string.mtproto_local_host_label)) },
            shape = g.buttonShape,
            modifier = Modifier.fillMaxWidth().testTag("connection.localHost"),
            colors = OutlinedTextFieldDefaults.colors(
                disabledTextColor = MaterialTheme.colorScheme.onSurface,
                disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            singleLine = true,
        )
        OutlinedTextField(
            value = port,
            onValueChange = onPortChange,
            enabled = portEnabled,
            label = { Text(stringResource(R.string.proxy_port_label)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = g.buttonShape,
            modifier = Modifier.fillMaxWidth().testTag("connection.port"),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            singleLine = true,
        )
    }
}

@Composable
private fun MtProtoFrontendDetails(
    config: MtProtoProxyConfig,
    status: MtProtoUiStatus,
    controlsEnabled: Boolean,
    onFakeTlsDomainChange: (String) -> Unit,
    onFakeTlsPassthroughChange: (Boolean) -> Unit,
    onRegenerateSecret: () -> Unit,
    onCopyTelegramLink: () -> Unit,
    onShareTelegramLink: () -> Unit,
) {
    val isFakeTlsDomainValid = config.fakeTlsDomain.isBlank() ||
        MtProtoFakeTlsDomain.isValid(MtProtoFakeTlsDomain.normalize(config.fakeTlsDomain))
    val fakeTlsPassthroughAvailable = config.fakeTlsDomain.isNotBlank() &&
        isFakeTlsDomainValid
    OutlinedTextField(
        value = config.fakeTlsDomain,
        onValueChange = { value ->
            if (value.length <= 253) {
                onFakeTlsDomainChange(value)
            }
        },
        enabled = controlsEnabled,
        isError = config.fakeTlsDomain.isNotBlank() && !isFakeTlsDomainValid,
        label = { Text(stringResource(R.string.mtproto_fake_tls_domain_label)) },
        supportingText = {
            if (config.fakeTlsDomain.isNotBlank() && !isFakeTlsDomainValid) {
                Text(stringResource(R.string.mtproto_validation_fake_tls_domain_invalid))
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        singleLine = true,
    )

    SettingsToggleLine(
        label = stringResource(R.string.mtproto_fake_tls_passthrough_label),
        checked = config.fakeTlsPassthrough && fakeTlsPassthroughAvailable,
        onCheckedChange = onFakeTlsPassthroughChange,
        enabled = controlsEnabled && fakeTlsPassthroughAvailable,
        modifier = Modifier.padding(top = 8.dp),
    )

    SettingsLabelValue(
        stringResource(R.string.mtproto_secret_status_label),
        stringResource(R.string.mtproto_secret_status_configured),
    )
    SettingsLabelValue(
        stringResource(R.string.mtproto_runtime_status_label),
        stringResource(status.labelRes()),
    )

    if (status == MtProtoUiStatus.MTPROTO_LOCAL_ONLY_LIMITED) {
        Text(
            text = stringResource(R.string.mtproto_local_only_limited_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(
            onClick = onRegenerateSecret,
            enabled = controlsEnabled,
            modifier = Modifier.fillMaxWidth(),
            shape = RegstarUiTokens.geometry.buttonShape,
            colors = ButtonDefaults.outlinedButtonColors(),
        ) {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = null,
                modifier = Modifier.padding(end = 8.dp),
            )
            Text(stringResource(R.string.mtproto_regenerate_secret))
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onCopyTelegramLink,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RegstarUiTokens.geometry.buttonShape,
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 8.dp),
                )
                Text(stringResource(R.string.mtproto_copy_link))
            }
            OutlinedButton(
                onClick = onShareTelegramLink,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RegstarUiTokens.geometry.buttonShape,
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 8.dp),
                )
                Text(stringResource(R.string.mtproto_share_link))
            }
        }
    }
}
