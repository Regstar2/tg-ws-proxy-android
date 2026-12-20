package com.amurcanov.tgwsproxy

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.CancellationException

/** Async startup check. This dialog never blocks app/proxy initialization. */
@Composable
internal fun AppUpdateStartupPrompt(enabledForLaunch: Boolean) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val preferences = remember { AppUpdatePreferences(appContext) }
    var release by remember { mutableStateOf<GitHubReleaseInfo?>(null) }

    LaunchedEffect(enabledForLaunch) {
        if (!enabledForLaunch) return@LaunchedEffect
        // The release check also refreshes the shared cache when prompts are
        // disabled; the preference controls the dialog, not manual updates.
        val candidate = try {
            val info = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
            val installedVersion = info.versionName.orEmpty()
            val installedCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            (AppUpdateCheckRepository.check(
                appContext, installedVersion, installedCode,
            ) as? UpdateDecision.Available)?.release
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("TgWsProxyUpdate", "Startup release check failed: ${error.javaClass.simpleName}")
            null
        }
        val canPrompt = preferences.shouldShow()
        Log.i(
            "TgWsProxyUpdate",
            "Startup update state=${if (candidate != null) "candidate" else "no-newer-release"}; " +
                "reminders=${preferences.enabled}; eligibleToPrompt=$canPrompt",
        )
        if (candidate != null &&
            AppUpdateAssetSelector.select(candidate, android.os.Build.SUPPORTED_ABIS.orEmpty().toList()) != null &&
            canPrompt
        ) release = candidate
    }

    val available = release ?: return
    val size = AppUpdateAssetSelector.select(available, android.os.Build.SUPPORTED_ABIS.orEmpty().toList())?.apk?.size ?: return

    val themeMode = appContext.getSharedPreferences("ProxyPrefs", Context.MODE_PRIVATE)
        .getString("theme_mode", "System")
    val dark = when (themeMode) {
        "Light" -> false
        "Dark" -> true
        else -> isSystemInDarkTheme()
    }

    UpdateAvailableDialog(
        colors = RegstarUiTokens.palette(dark).colors,
        tagName = available.tagName,
        apkSize = size,
        onDismiss = {
            preferences.remindLater()
            release = null
        },
        onLater = {
            preferences.remindLater()
            release = null
        },
        onDownload = {
            // A re-created MainActivity must not show the same popup over an
            // in-progress or pending system installation.
            preferences.remindLater()
            release = null
            val activity = context.findUpdateHostActivity()
            if (activity != null) {
                // Download and verification run independently of this dialog.
                // The system installer opens directly when Android permits it.
                AppUpdateQuickFlow.start(activity, available)
            } else {
                // Defensive fallback for unusual Compose context wrappers.
                context.startActivity(
                    Intent(context, UpdateActivity::class.java)
                        .putExtra(UpdateActivity.EXTRA_START_DOWNLOAD, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        },
        onDisableReminders = {
            preferences.enabled = false
            release = null
        },
    )
}

@Composable
internal fun UpdateAvailableDialog(
    tagName: String,
    apkSize: Long,
    onDismiss: () -> Unit,
    onLater: () -> Unit,
    onDownload: () -> Unit,
    onDisableReminders: () -> Unit,
    colors: ColorScheme = MaterialTheme.colorScheme,
) {
    val g = RegstarUiTokens.geometry
    RegstarSupportDialog(
        colors = colors,
        title = stringResource(R.string.update_prompt_title, tagName),
        onDismissRequest = onDismiss,
        actions = {
            RegstarSupportActions { target ->
                TextButton(onClick = onLater, modifier = target, shape = g.buttonShape) {
                    Text(stringResource(R.string.update_later))
                }
                Button(onClick = onDownload, modifier = target, shape = g.buttonShape) {
                    Text(stringResource(R.string.update_download_install))
                }
                TextButton(
                    onClick = onDisableReminders,
                    modifier = target,
                    shape = g.buttonShape,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                ) { Text(stringResource(R.string.update_disable_reminders)) }
            }
        },
    ) {
        Text(stringResource(R.string.update_prompt_subtitle, apkSize / 1048576.0),
            style = MaterialTheme.typography.bodyLarge)
    }
}

private fun Context.findUpdateHostActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}
