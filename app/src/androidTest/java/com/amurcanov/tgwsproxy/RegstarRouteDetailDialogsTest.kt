package com.amurcanov.tgwsproxy

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTheme
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import com.amurcanov.tgwsproxy.ui.theme.regstarTouchTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RegstarRouteDetailDialogsTest {
    private val compose = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(ForegroundComposeHostRule()).around(compose)

    @Test fun lightEditorScrollAndActionsAtLargeFont() = verifyEditor(dark = false)
    @Test fun darkEditorScrollAndActionsAtLargeFont() = verifyEditor(dark = true)

    private fun verifyEditor(dark: Boolean) {
        var saves = 0
        var cancels = 0
        compose.setContent {
            val current = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(current.density, fontScale = 2f)) {
                RegstarUiTheme(dark) {
                    RouteDetailDialog(
                        onDismissRequest = { cancels++ },
                        title = { Text("Editor", style = MaterialTheme.typography.titleLarge) },
                        text = {
                            Column {
                                RouteDetailBadge("Profile status")
                                Spacer(Modifier.height(640.dp))
                                RouteDetailNotice("Check the input", error = true, announce = true)
                            }
                        },
                        confirmButton = {
                            TextButton(modifier = Modifier.testTag("detail.confirm").regstarTouchTarget(),
                                shape = RegstarUiTokens.geometry.buttonShape, onClick = { saves++ }) { Text("Save") }
                        },
                        dismissButton = {
                            TextButton(modifier = Modifier.testTag("detail.cancel").regstarTouchTarget(),
                                shape = RegstarUiTokens.geometry.buttonShape, onClick = { cancels++ }) { Text("Cancel") }
                        },
                    )
                }
            }
        }
        compose.onNodeWithText("Profile status").assertHasNoClickAction()
        val cancel = compose.onNodeWithTag("detail.cancel")
        val confirm = compose.onNodeWithTag("detail.confirm")
        confirm.performScrollTo().assertHeightIsAtLeast(48.dp)
        cancel.assertHeightIsAtLeast(48.dp)
        assertTrue(confirm.getUnclippedBoundsInRoot().top >= cancel.getUnclippedBoundsInRoot().bottom)
        confirm.performClick()
        cancel.performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(1, saves)
            assertEquals(1, cancels)
        }
    }
}
