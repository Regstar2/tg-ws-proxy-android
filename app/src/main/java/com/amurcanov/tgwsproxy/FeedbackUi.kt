package com.amurcanov.tgwsproxy

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat

private const val BUG_REPORT_URL =
    "https://github.com/Regstar2/tg-ws-proxy-android/issues/new?template=bug_report.yml"
private const val FEATURE_REQUEST_URL =
    "https://github.com/Regstar2/tg-ws-proxy-android/issues/new?template=feature_request.yml"

internal fun safeFeedbackContext(context: Context): String {
    val packageInfo = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0)
    }.getOrNull()
    val versionName = packageInfo?.versionName ?: "unknown"
    val versionCode = if (packageInfo == null) {
        "unknown"
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        packageInfo.longVersionCode.toString()
    } else {
        @Suppress("DEPRECATION")
        packageInfo.versionCode.toString()
    }
    val manufacturer = Build.MANUFACTURER.trim().ifBlank { "unknown" }
    val model = Build.MODEL.trim().ifBlank { "unknown" }

    return buildString {
        appendLine("TgWsProxy: $versionName ($versionCode)")
        appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        append("Device: $manufacturer $model")
    }
}

private fun openFeedbackForm(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Exception) {
        val clipboard = ContextCompat.getSystemService(context, ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText("GitHub feedback form", url))
        Toast.makeText(context, context.getString(R.string.feedback_open_failed), Toast.LENGTH_LONG).show()
    }
}

@Composable
fun FeedbackSettingsCard(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val safeContext = remember(context) { safeFeedbackContext(context) }

    val g = RegstarUiTokens.geometry
    val action = Modifier.fillMaxWidth().heightIn(min = g.minTouch)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = g.md),
        shape = RoundedCornerShape(g.cardRadius),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(g.cardPadding),
            verticalArrangement = Arrangement.spacedBy(g.md),
        ) {
            Text(
                text = stringResource(R.string.feedback_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                shape = g.buttonShape,
                onClick = { openFeedbackForm(context, BUG_REPORT_URL) },
                modifier = action,
            ) {
                Text(stringResource(R.string.feedback_report_bug))
            }
            OutlinedButton(
                shape = g.buttonShape,
                onClick = { openFeedbackForm(context, FEATURE_REQUEST_URL) },
                modifier = action,
            ) {
                Text(stringResource(R.string.feedback_request_feature))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                text = stringResource(R.string.feedback_safe_context_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = safeContext,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                shape = g.buttonShape,
                onClick = {
                    val clipboard = ContextCompat.getSystemService(context, ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText("TgWsProxy app/device info", safeContext))
                    Toast.makeText(
                        context,
                        context.getString(R.string.feedback_context_copied),
                        Toast.LENGTH_SHORT,
                    ).show()
                },
                modifier = action,
            ) {
                Text(stringResource(R.string.feedback_copy_context))
            }
            Text(
                text = stringResource(R.string.feedback_privacy_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
