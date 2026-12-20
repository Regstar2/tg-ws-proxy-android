package com.amurcanov.tgwsproxy

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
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
class RegstarWorkerWarpPanelTest {
    private val compose = createComposeRule()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(ForegroundComposeHostRule()).around(compose)

    @Test fun summaryFits390dpAndDisclosureReaches48dp() = checkLayout(390, 1f)

    @Test fun summariesReflowAt320dpAndDoubleFont() = checkLayout(320, 2f)

    private fun checkLayout(outerDp: Int, fontScale: Float) {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        var opened = 0
        var imported = 0
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = fontScale)) {
                RegstarUiTheme(dark = true) {
                    // Model the real Scaffold, with finite content height and a separate footer.
                    Scaffold(
                        modifier = Modifier.width(outerDp.dp).height(600.dp),
                        bottomBar = {
                            AwgWarpCreateProfileActions(
                                isProxyRunning = false,
                                importBusy = false,
                                onImport = { imported++ },
                                onCreate = { opened++ },
                            )
                        },
                    ) { insets ->
                        Column(Modifier.padding(insets).verticalScroll(rememberScrollState())) {
                            RouteCompactMetric("Metric", "Value")
                            AwgWarpProfilesPage(
                                state = rememberAwgWarpProfilesUiState(isProxyRunning = false),
                                isProxyRunning = false,
                                onOpenDetails = {},
                            )
                        }
                    }
                }
            }
        }
        val label = compose.onNodeWithText("Metric", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val value = compose.onNodeWithText("Value", useUnmergedTree = true).getUnclippedBoundsInRoot()
        if (fontScale == 1f) {
            assertEquals(label.top.value, value.top.value, 1f)
            assertTrue(value.left >= label.right)
        } else {
            assertTrue(value.top >= label.bottom)
            assertEquals(label.left.value, value.left.value, 1f)
        }

        val save = compose.onNodeWithText(ctx.getString(R.string.awg_warp_create_profile))
        val importButton = compose.onNodeWithText(ctx.getString(R.string.awg_warp_import_profile))
        val registrationHeading = compose.onNodeWithText(ctx.getString(R.string.awg_warp_registration_section_title))
        val registration = compose.onNodeWithText(ctx.getString(R.string.warp_bootstrap_settings_title))
        val url = compose.onNodeWithText(ctx.getString(R.string.warp_bootstrap_worker_url))
        val createBounds = save.assertIsDisplayed().assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
        val importBounds = importButton.assertIsDisplayed().assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
        assertEquals(createBounds.right.value - createBounds.left.value, importBounds.right.value - importBounds.left.value, 1f)
        if (fontScale >= 2f) {
            assertEquals(createBounds.left.value, importBounds.left.value, 1f)
            assertTrue(importBounds.bottom <= createBounds.top)
        }
        registrationHeading.performScrollTo().assertIsDisplayed()
        url.assertDoesNotExist()
        registration.performScrollTo().assertHasClickAction().assertHeightIsAtLeast(48.dp).performClick()
        url.performScrollTo().assertIsDisplayed()
        assertTrue(url.getUnclippedBoundsInRoot().bottom <= minOf(createBounds.top, importBounds.top))
        assertEquals(createBounds, save.assertIsDisplayed().getUnclippedBoundsInRoot())
        assertEquals(importBounds, importButton.assertIsDisplayed().getUnclippedBoundsInRoot())
        importButton.performClick()
        save.performClick()
        registration.performScrollTo().performClick()
        url.assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, imported)
            assertEquals(1, opened)
        }
    }

    @Test fun warpProfilePickerShowsAndChangesTheActiveProfile() {
        var selection = "second"
        compose.setContent {
            RegstarUiTheme(dark = true) {
                var current by remember { mutableStateOf(selection) }
                AwgWarpProfilePicker(
                    profiles = listOf(AwgWarpProfileChoice("first", "First profile"), AwgWarpProfileChoice("second", "Second profile")),
                    selectedId = current,
                    canEdit = true,
                    onSelect = { current = it; selection = it },
                )
            }
        }
        compose.onNodeWithText("Second profile").assertIsDisplayed()
        compose.onNodeWithTag("warp.profile.picker").performClick()
        compose.onNodeWithText("First profile").assertIsDisplayed().performClick()
        compose.onNodeWithText("First profile").assertIsDisplayed()
        compose.runOnIdle { assertEquals("first", selection) }
    }

    @Test fun onlyASelectedProfileShowsStatusAboveThePicker() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val selected = mutableStateOf(true)
        val profile = AwgWarpProfileMetadata(
            id = "test",
            name = "Fixture profile",
            source = AwgWarpProfileSource.IMPORTED,
            createdAtMs = 10L,
            health = AwgWarpProfileHealth.WORKING,
        )
        compose.setContent {
            RegstarUiTheme(dark = true) {
                Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                    AwgWarpProfilesPage(
                        state = AwgWarpProfilesUiState(
                            profiles = listOf(AwgWarpProfileSummary(profile, selected.value, endpoint = null)),
                            importBusy = false,
                            message = null,
                            onImport = {},
                            onSelect = {},
                        ),
                        isProxyRunning = false,
                        onOpenDetails = {},
                    )
                }
            }
        }
        val state = compose.onNodeWithText(ctx.getString(R.string.awg_warp_state), useUnmergedTree = true)
        val picker = compose.onNodeWithTag("warp.profile.picker")
        assertTrue(state.getUnclippedBoundsInRoot().bottom <= picker.getUnclippedBoundsInRoot().top)
        compose.runOnIdle { selected.value = false }
        state.assertDoesNotExist()
        picker.assertIsDisplayed()
    }

    @Test fun emptyWarpProfilePickerIsDisabled() {
        compose.setContent {
            RegstarUiTheme(dark = true) {
                AwgWarpProfilePicker(profiles = emptyList(), selectedId = null, canEdit = true, onSelect = {})
            }
        }
        compose.onNodeWithTag("warp.profile.picker").assertIsDisplayed().assertIsNotEnabled()
    }
}
