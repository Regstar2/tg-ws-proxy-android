package com.amurcanov.tgwsproxy

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import com.amurcanov.tgwsproxy.ui.theme.regstarTouchTarget

@Composable
internal fun RegstarTutorialReplayAction(onClick: () -> Unit) {
    val g = RegstarUiTokens.geometry
    OutlinedButton(
        modifier = Modifier.fillMaxWidth().regstarTouchTarget(),
        shape = g.buttonShape,
        onClick = onClick,
    ) {
        Icon(Icons.Filled.Replay, contentDescription = null, modifier = Modifier.size(g.iconSize))
        Spacer(Modifier.width(g.sm))
        Text(stringResource(R.string.help_show_onboarding), textAlign = TextAlign.Center)
    }
}

@Composable
internal fun RegstarAboutSecondaryActions(onRepository: () -> Unit, onCopy: () -> Unit) {
    val g = RegstarUiTokens.geometry
    val secondary: @Composable (Modifier) -> Unit = { modifier ->
        listOf(R.string.about_open_repo to onRepository, R.string.about_copy_version to onCopy).forEach { (label, action) ->
            OutlinedButton(
                modifier = modifier.regstarTouchTarget(),
                shape = g.buttonShape,
                onClick = action,
                contentPadding = PaddingValues(horizontal = g.md, vertical = g.sm),
            ) { Text(stringResource(label), textAlign = TextAlign.Center) }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 312.dp && LocalDensity.current.fontScale <= 1.15f) {
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(g.sm),
            ) {
                secondary(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(g.xs)) {
                secondary(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
internal fun RegstarDialogClose(modifier: Modifier, onClick: () -> Unit) {
    TextButton(modifier = modifier, shape = RegstarUiTokens.geometry.buttonShape, onClick = onClick) {
        Text(stringResource(R.string.info_close), textAlign = TextAlign.Center)
    }
}
