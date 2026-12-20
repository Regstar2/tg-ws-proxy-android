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
internal fun RegstarDeveloperSupportButton(onOpen: (Intent) -> Unit) {
    val g = RegstarUiTokens.geometry
    Button(
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.tertiary,
            contentColor = MaterialTheme.colorScheme.onTertiary,
        ),
        modifier = Modifier.fillMaxWidth().regstarTouchTarget(),
        shape = g.buttonShape,
        onClick = {
            onOpen(
                Intent(Intent.ACTION_VIEW, Uri.parse(DONATION_URL))
                    .addCategory(Intent.CATEGORY_BROWSABLE),
            )
        },
    ) {
        Icon(Icons.Filled.Favorite, contentDescription = null, modifier = Modifier.size(g.iconSize))
        Spacer(Modifier.width(g.sm))
        Text(stringResource(R.string.about_support_developer), modifier = Modifier.weight(1f, fill = false), textAlign = TextAlign.Center)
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
