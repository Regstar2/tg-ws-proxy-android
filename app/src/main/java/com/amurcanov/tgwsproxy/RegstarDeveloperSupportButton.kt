package com.amurcanov.tgwsproxy

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import com.amurcanov.tgwsproxy.ui.theme.regstarTouchTarget

private const val DONATION_URL = "https://boosty.to/regstar/donate"

@Composable
internal fun RegstarDeveloperSupportButton(
    subtle: Boolean = false,
    onOpen: (Intent) -> Unit,
) {
    val g = RegstarUiTokens.geometry
    val modifier = Modifier.fillMaxWidth().regstarTouchTarget()
    val open = { onOpen(Intent(Intent.ACTION_VIEW, Uri.parse(DONATION_URL))
        .addCategory(Intent.CATEGORY_BROWSABLE)) }
    val content: @Composable RowScope.() -> Unit = {
        Icon(Icons.Filled.Favorite, contentDescription = null, modifier = Modifier.size(g.iconSize))
        Spacer(Modifier.width(g.sm))
        Text(stringResource(R.string.about_support_developer), modifier = Modifier.weight(1f, fill = false), textAlign = TextAlign.Center)
    }
    if (subtle) {
        TextButton(
            onClick = open, modifier = modifier, shape = g.buttonShape, content = content,
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.tertiary),
        )
    } else {
        Button(
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.tertiary,
                contentColor = MaterialTheme.colorScheme.onTertiary,
            ),
            onClick = open, modifier = modifier, shape = g.buttonShape, content = content,
        )
    }
}

internal fun openDeveloperSupport(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.open_link_failed, Toast.LENGTH_SHORT).show()
    } catch (_: SecurityException) {
        Toast.makeText(context, R.string.open_link_failed, Toast.LENGTH_SHORT).show()
    }
}
