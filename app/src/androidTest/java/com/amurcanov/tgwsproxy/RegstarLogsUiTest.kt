package com.amurcanov.tgwsproxy

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RegstarLogsUiTest {
    private val compose = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(ForegroundComposeHostRule()).around(compose)

    private fun action(id: Int) = compose.onNodeWithText(
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id),
    )

    @Test fun runtimeAndPersistentActionsKeepSeparateCallbacksAndSavingState() {
        val clicks = mutableListOf<String>()
        val isSaving = mutableStateOf(false)
        compose.setContent {
            RegstarUiTheme(dark = true) {
                Column(Modifier.width(352.dp).height(600.dp).verticalScroll(rememberScrollState())) {
                    RuntimeLogSettingsCard(
                        logsEnabled = true, folderSelected = false, status = "", isSaving = isSaving.value,
                        onLogsEnabledChange = {}, onChooseFolder = { clicks += "folder" },
                        onOpen = { clicks += "open" }, onSave = { clicks += "save" },
                    )
                    PersistentLogSettingsActions(
                        onExport = { clicks += "export" }, onRequestClear = { clicks += "confirm" },
                    )
                }
            }
        }
        action(R.string.report_folder_button).performScrollTo().performClick()
        action(R.string.logs_show_runtime).performScrollTo().performClick()
        action(R.string.save_logs).performScrollTo().performClick()
        checkEqualBounds(R.string.persistent_logs_export, R.string.persistent_logs_clear)
        action(R.string.persistent_logs_export).performScrollTo().performClick()
        action(R.string.persistent_logs_clear).performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(listOf("folder", "open", "save", "export", "confirm"), clicks)
            isSaving.value = true
        }
        action(R.string.saving_logs).performScrollTo().assertIsNotEnabled()
    }

    @Test fun largeTypeRuntimeDialogPinsCloseAndStacksEqualActions() {
        val clicks = mutableListOf<String>()
        val shown = mutableStateOf(true)
        val lines = List(48) { "12-20 12:00:00.001 I/Test(1): INFO  [fixture:$it]" }
        compose.setContent {
            val actual = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(actual.density, fontScale = 2f)) {
                RegstarUiTheme(dark = false) {
                    if (shown.value) RuntimeLogsDialog(
                        colors = MaterialTheme.colorScheme, logs = lines, logsEnabled = true,
                        onDismiss = { clicks += "close"; shown.value = false },
                        onCopy = { clicks += "copy" }, onSave = { clicks += "save" },
                    )
                }
            }
        }

        val close = action(R.string.info_close).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        val pinnedBounds = close.getUnclippedBoundsInRoot()
        compose.onNodeWithText("[fixture:0]", substring = true).performScrollTo().assertIsDisplayed()
        assertEquals(pinnedBounds, close.assertIsDisplayed().getUnclippedBoundsInRoot())

        checkEqualBounds(R.string.copy_logs, R.string.save_logs, stacked = true)
        val copy = action(R.string.copy_logs)
        val save = action(R.string.save_logs)
        // The pair is docked in a tall dialog; it may scroll in a very short window.
        if (copy.getUnclippedBoundsInRoot().bottom > pinnedBounds.top) copy.performScrollTo()
        copy.assertIsDisplayed().performClick()
        if (save.getUnclippedBoundsInRoot().bottom > pinnedBounds.top) save.performScrollTo()
        save.assertIsDisplayed().performClick()
        assertEquals(pinnedBounds, close.getUnclippedBoundsInRoot())
        close.performClick().assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf("copy", "save", "close"), clicks) }
    }

    private fun checkEqualBounds(first: Int, second: Int, stacked: Boolean = false) {
        val a = action(first).assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
        val b = action(second).assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
        assertEquals((a.right - a.left).value, (b.right - b.left).value, 1f)
        assertEquals((a.bottom - a.top).value, (b.bottom - b.top).value, 1f)
        if (stacked) {
            assertEquals(a.left.value, b.left.value, 1f)
            assertTrue(b.top >= a.bottom)
        }
    }
}
