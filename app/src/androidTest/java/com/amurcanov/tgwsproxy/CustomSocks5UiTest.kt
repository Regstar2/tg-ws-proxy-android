package com.amurcanov.tgwsproxy

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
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
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    CustomSocks5Settings(records, { next -> records = next; saved = next; null })
                }
            }
        }
        fun add(name: String, host: String) {
            compose.onNodeWithTag("customSocks5.add").performScrollTo().performClick()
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
}
