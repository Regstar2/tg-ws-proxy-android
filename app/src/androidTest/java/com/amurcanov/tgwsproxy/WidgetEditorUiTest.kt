package com.amurcanov.tgwsproxy

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetEditorUiTest {
    private val compose = createComposeRule()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(ForegroundComposeHostRule()).around(compose)

    @Test fun toggleOnlyHidesClientChoicesAndCanBeSavedWithoutTelegram() {
        var saved: WidgetMode? = null
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent {
            RegstarUiTheme(dark = false) {
                WidgetEditorContent(
                    clients = emptyMap(), initialClient = "", initialCaption = "", onCancel = {},
                    onSave = { _, _, mode -> saved = mode; null },
                )
            }
        }
        compose.onNodeWithText(context.getString(R.string.widget_mode_toggle)).performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.widget_choose_client)).assertDoesNotExist()
        compose.onNodeWithTag("widgetEditor.preview").assertTextEquals(context.getString(R.string.widget_proxy_caption))
        compose.onNodeWithTag("widgetEditor.save").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(WidgetMode.TOGGLE, saved) }
    }

    @Test fun customCaptionPreviewsWhileChangingClientAndOnlyPersistsOnSave() {
        var saved: Pair<String, String>? = null
        val reset = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.widget_caption_reset)
        compose.setContent {
            val displayDensity = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(displayDensity, 1.5f)) {
                RegstarUiTheme(dark = true) {
                    Box(Modifier.size(320.dp, 600.dp)) {
                        WidgetEditorContent(
                            clients = mapOf("telegram" to "Telegram", "alternative" to "Telegram X"),
                            initialClient = "telegram",
                            initialCaption = "Работа",
                            onCancel = {},
                            onSave = { client, caption, _ -> saved = client to caption; null },
                        )
                    }
                }
            }
        }
        compose.onNodeWithTag("widgetEditor.preview").assertTextEquals("Работа")
        compose.onNodeWithText("Telegram X").performScrollTo().performClick()
        compose.onNodeWithTag("widgetEditor.preview").assertTextEquals("Работа")
        compose.onNodeWithTag("widgetEditor.caption").performScrollTo().performTextReplacement("Мой Telegram")
        compose.onNodeWithTag("widgetEditor.preview").assertTextEquals("Мой Telegram")
        compose.runOnIdle { assertNull(saved) }
        compose.onNodeWithText(reset).performScrollTo().performClick()
        compose.onNodeWithTag("widgetEditor.preview").assertTextEquals("Telegram X")
        compose.onNodeWithTag("widgetEditor.save").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("alternative" to "", saved) }
    }
}
