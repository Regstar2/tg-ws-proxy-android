package com.amurcanov.tgwsproxy

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTheme
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RegstarSupportLayoutTest {
    private val compose = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(ForegroundComposeHostRule()).around(compose)

    @Test fun compactLightAtLargeFont() = verifyCompactActions(dark = false)
    @Test fun compactDarkAtLargeFont() = verifyCompactActions(dark = true)

    private fun verifyCompactActions(dark: Boolean) {
        val clicks = mutableListOf<String>()
        val shape = RegstarUiTokens.geometry.buttonShape
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                RegstarUiTheme(dark = dark) {
                    Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        RegstarSupportActions { target ->
                            TextButton(
                                onClick = { clicks.add("later") },
                                modifier = target.testTag("support.later"),
                                shape = shape,
                            ) { Text("Remind me about this update later") }
                            Button(
                                onClick = { clicks.add("install") },
                                modifier = target.testTag("support.install"),
                                shape = shape,
                            ) { Text("Download and install the verified update") }
                        }
                    }
                }
            }
        }
        val later = compose.onNodeWithTag("support.later")
        val install = compose.onNodeWithTag("support.install")
        val laterBounds = later.getUnclippedBoundsInRoot()
        val installBounds = install.getUnclippedBoundsInRoot()
        assertTrue("Long labels at 200% must stack", installBounds.top >= laterBounds.bottom)
        assertTrue(laterBounds.right - laterBounds.left >= 48.dp && installBounds.right - installBounds.left >= 48.dp)
        later.performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        install.performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        compose.runOnIdle { assertEquals(listOf("later", "install"), clicks) }
    }
}
