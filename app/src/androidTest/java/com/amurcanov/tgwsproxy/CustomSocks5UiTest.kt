package com.amurcanov.tgwsproxy

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTheme
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import kotlin.math.abs
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CustomSocks5UiTest {
    private val compose = createComposeRule()
    @get:Rule val rules: RuleChain =
        RuleChain.outerRule(ForegroundComposeHostRule()).around(compose)

    @Test fun routeEditorEntryAndCustomProxyEditorExposeDistinctControls() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        var opened = false
        compose.setContent {
            MaterialTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    CloudflareOverviewContent(
                        domainsSummary = "0", workerSummary = "0", warpSummary = "0",
                        canCheck = false, onOpenProxyDomains = {}, onOpenWorkerPool = {},
                        onOpenAwgWarp = {}, onTestCfDomains = {}, onOpenWorkerHelp = {},
                        customSummary = "0", onOpenCustom = { opened = true },
                    )
                }
            }
        }
        compose.onNodeWithText(ctx.getString(R.string.custom_socks5_title))
            .performScrollTo().performClick()
        compose.runOnIdle { assertTrue(opened) }
        assertEquals(CloudflareSettingsPage.OVERVIEW, CloudflareSettingsPage.CUSTOM_SOCKS5.parentPage())
        assertEquals(R.string.custom_socks5_title, CloudflareSettingsPage.CUSTOM_SOCKS5.toolbarTitleRes())
    }

    @Test fun addMultipleRecordsAndToggleVisibilityWithoutDeleting() {
        var saved = emptyList<CustomSocks5Proxy>()
        compose.setContent {
            MaterialTheme {
                var records by remember { mutableStateOf(emptyList<CustomSocks5Proxy>()) }
                CustomSocks5Settings(records, { next -> records = next; saved = next; null })
            }
        }
        fun add(name: String, host: String) {
            compose.onNodeWithTag("customSocks5.add").assertIsDisplayed().performClick()
            compose.onNodeWithTag("customSocks5.name").performTextInput(name)
            compose.onNodeWithTag("customSocks5.host").performTextInput(host)
            compose.onNodeWithTag("customSocks5.save").performClick()
            compose.waitForIdle()
        }
        add("First", "proxy1.example")
        add("Second", "proxy2.example")
        lateinit var first: CustomSocks5Proxy
        lateinit var second: CustomSocks5Proxy
        compose.runOnIdle {
            assertEquals(2, saved.size)
            first = saved[0]; second = saved[1]
            assertNotEquals(first.id, second.id)
        }
        compose.onNodeWithTag("customSocks5.visible.${first.id}").performScrollTo().assertIsOn().performClick().assertIsOff()
        compose.runOnIdle {
            assertEquals(2, saved.size)
            assertFalse(saved[0].visible)
            assertTrue(saved[1].visible)
        }
        compose.onNodeWithTag("customSocks5.row.${second.id}").performScrollTo().assertExists()
    }

    @Test fun authenticatedEditorStoresOpaqueReferenceAndMasksPassword() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val vault = Socks5CredentialVault(ctx)
        var saved: CustomSocks5Proxy? = null
        compose.setContent {
            var records by remember { mutableStateOf(emptyList<CustomSocks5Proxy>()) }
            MaterialTheme { CustomSocks5Settings(records, { next -> records = next; saved = next.single(); null }) }
        }
        try {
            compose.onNodeWithTag("customSocks5.add").performClick()
            compose.onNodeWithTag("customSocks5.name").performTextInput("Fixture")
            compose.onNodeWithTag("customSocks5.host").performTextInput("fixture.example")
            compose.onNodeWithTag("customSocks5.auth").performScrollTo().performClick()
            compose.onNodeWithTag("customSocks5.user").performScrollTo().performTextInput("fixture-user")
            val password = compose.onNodeWithTag("customSocks5.password").performScrollTo()
            password.performTextInput("fixture-password")
            assertTrue(password.fetchSemanticsNode().config.contains(androidx.compose.ui.semantics.SemanticsProperties.Password))
            compose.onNodeWithTag("customSocks5.save").performClick()
            compose.waitUntil(10000) { saved != null }
            val record = requireNotNull(saved)
            assertNotNull(record.authRef)
            assertArrayEquals(Socks5Auth.packet("fixture-user", "fixture-password"), vault.read(record))
            assertTrue(runCatching { vault.read(record.copy(host = "other.example")) }.isFailure)
            compose.onNodeWithText("fixture-user").assertDoesNotExist()
            compose.onNodeWithTag("customSocks5.edit.${record.id}").performScrollTo().performClick()
            compose.waitUntil(10000) {
                compose.onAllNodesWithText("fixture-user").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("fixture-user").assertExists()
            compose.onNodeWithText("fixture-password").assertDoesNotExist()
            compose.onNodeWithText(ctx.getString(R.string.custom_socks5_password_saved)).assertExists()
            compose.onNodeWithTag("customSocks5.save").performClick()
            compose.runOnIdle { assertEquals(record.authRef, saved?.authRef) }
        } finally { saved?.authRef?.let(vault::remove) }
    }

    @Test fun primaryAddStaysAtBottomAt320dpAndLargeFontInBothThemes() {
        val records = (1..10).map { index ->
            CustomSocks5Proxy("00000000-0000-4000-8000-${index.toString().padStart(12, '0')}",
                "Proxy $index", "proxy$index.example", 1080 + index)
        }
        val dark = mutableStateOf(true)
        compose.setContent {
            RegstarUiTheme(dark.value) {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Box(Modifier.widthIn(max = 320.dp).fillMaxWidth().fillMaxHeight()) {
                            CustomSocks5Settings(records, { null })
                        }
                    }
                }
            }
        }
        val add = compose.onNodeWithTag("customSocks5.add").assertIsDisplayed()
        val before = add.fetchSemanticsNode().boundsInRoot
        val screen = compose.onNodeWithTag("customSocks5.screen").fetchSemanticsNode().boundsInRoot
        val list = compose.onNodeWithTag("customSocks5.list").fetchSemanticsNode().boundsInRoot
        assertTrue("CTA should be at the safe bottom", abs(screen.bottom - before.bottom) <= 2f)
        assertTrue("Scrolling list must not overlap CTA", list.bottom <= before.top)
        compose.onNodeWithTag("customSocks5.row.${records.last().id}").performScrollTo().assertIsDisplayed()
        assertEquals(before, add.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)

        fun assertPrimaryColor(darkTheme: Boolean) {
            val pixels = add.captureToImage().toPixelMap()
            val actual = pixels[(pixels.width / 12).coerceAtLeast(1), pixels.height / 2]
            val expected = RegstarUiTokens.palette(darkTheme).colors.primary
            assertTrue("CTA must use the Regstar primary accent",
                abs(actual.red - expected.red) < 0.05f &&
                    abs(actual.green - expected.green) < 0.05f &&
                    abs(actual.blue - expected.blue) < 0.05f)
        }
        assertPrimaryColor(true)
        compose.runOnIdle { dark.value = false }
        compose.waitForIdle()
        assertPrimaryColor(false)
        add.assertIsDisplayed()
    }
}
