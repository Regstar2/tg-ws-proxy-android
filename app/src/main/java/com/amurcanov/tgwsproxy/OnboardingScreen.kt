package com.amurcanov.tgwsproxy

import androidx.compose.ui.semantics.clearAndSetSemantics

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import com.amurcanov.tgwsproxy.ui.theme.regstarTouchTarget

@Composable
fun OnboardingDialog(
    colors: ColorScheme,
    onComplete: (dontShowAgain: Boolean) -> Unit,
    onDismiss: (dontShowAgain: Boolean) -> Unit,
) {
    val pages = listOf(
        stringResource(R.string.onboarding_page1),
        stringResource(R.string.onboarding_page2),
        stringResource(R.string.onboarding_page3),
        stringResource(R.string.onboarding_page4),
        stringResource(R.string.onboarding_page5),
    )
    var page by remember { mutableIntStateOf(0) }
    var dontShowAgain by remember { mutableStateOf(false) }
    val pageScroll = rememberScrollState()
    LaunchedEffect(page) { pageScroll.scrollTo(0) }

    RegstarSupportDialog(
        colors = colors,
        title = stringResource(R.string.onboarding_title),
        onDismissRequest = { onDismiss(dontShowAgain) },
        scroll = pageScroll,
        subtitle = {
            Text(
                stringResource(R.string.onboarding_step, page + 1, pages.size),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = colors.onSurfaceVariant,
            )
            LinearProgressIndicator(
                progress = (page + 1).toFloat() / pages.size,
                modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
                color = colors.primary,
                trackColor = colors.outlineVariant,
            )
        },
        actions = {
            Column(verticalArrangement = Arrangement.spacedBy(RegstarUiTokens.geometry.xs)) {
                TextButton(
                    shape = RegstarUiTokens.geometry.buttonShape,
                    onClick = { dontShowAgain = !dontShowAgain },
                    modifier = Modifier.fillMaxWidth().regstarTouchTarget()
                        .semantics { selected = dontShowAgain },
                ) {
                    Text(
                        if (dontShowAgain) stringResource(R.string.onboarding_dont_show_checked)
                        else stringResource(R.string.onboarding_dont_show),
                    )
                }
                RegstarSupportActions { target ->
                    if (page > 0) {
                        TextButton(shape = RegstarUiTokens.geometry.buttonShape, onClick = { page -= 1 }, modifier = target) {
                            Text(stringResource(R.string.onboarding_back))
                        }
                    }
                    TextButton(shape = RegstarUiTokens.geometry.buttonShape, onClick = { onDismiss(dontShowAgain) }, modifier = target) {
                        Text(stringResource(R.string.onboarding_skip))
                    }
                }
            }
        },
        pinnedAction = { target ->
            Button(
                shape = RegstarUiTokens.geometry.buttonShape,
                onClick = {
                    if (page < pages.lastIndex) page += 1 else onComplete(dontShowAgain)
                },
                modifier = target,
            ) {
                Text(
                    if (page < pages.lastIndex) stringResource(R.string.onboarding_next)
                    else stringResource(R.string.onboarding_done),
                )
            }
        },
    ) {
        Text(pages[page], style = MaterialTheme.typography.bodyLarge)
    }
}
