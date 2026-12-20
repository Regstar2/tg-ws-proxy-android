package com.amurcanov.tgwsproxy

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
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
class RegstarAuditLayoutTest {
    private val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule val rules: RuleChain = RuleChain.outerRule(ForegroundComposeHostRule()).around(compose)

    @Test fun onboardingPrimaryIsAlwaysVisibleAtLargeType() {
        var completions = 0
        var dismissals = 0
        compose.setContent {
            RegstarUiTheme(dark = true) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    OnboardingDialog(
                        colors = MaterialTheme.colorScheme,
                        onComplete = { completions++ },
                        onDismiss = { dismissals++ },
                    )
                }
            }
        }

        for (page in 1..5) {
            compose.onNodeWithText(context.getString(R.string.onboarding_step, page, 5)).assertIsDisplayed()
            val label = if (page == 5) R.string.onboarding_done else R.string.onboarding_next
            compose.onNodeWithText(context.getString(label))
                .assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp)
                .performTouchInput { click() }
        }
        compose.runOnIdle {
            assertEquals(1, completions)
            assertEquals(0, dismissals)
        }
    }

    @Test fun onboardingBackAndSkipStillWorkAtLargeType() {
        var skipped: Boolean? = null
        compose.setContent {
            RegstarUiTheme(dark = false) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    OnboardingDialog(
                        colors = MaterialTheme.colorScheme,
                        onComplete = { error("Onboarding was not completed") },
                        onDismiss = { skipped = it },
                    )
                }
            }
        }

        compose.onNodeWithText(context.getString(R.string.onboarding_next))
            .assertIsDisplayed().performTouchInput { click() }
        compose.onNodeWithText(context.getString(R.string.onboarding_back))
            .performScrollTo().assertIsDisplayed().performTouchInput { click() }
        compose.onNodeWithText(context.getString(R.string.onboarding_step, 1, 5)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.onboarding_dont_show))
            .performScrollTo().performTouchInput { click() }
        compose.onNodeWithText(context.getString(R.string.onboarding_skip))
            .performScrollTo().assertIsDisplayed().performTouchInput { click() }
        compose.runOnIdle { assertEquals(true, skipped) }
    }

    @Test fun tipsCloseStaysVisibleWhileContentScrollsAtLargeType() {
        var dismissed = false
        compose.setContent {
            RegstarUiTheme(dark = false) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    TipsDialog(
                        colors = MaterialTheme.colorScheme,
                        onDismiss = { dismissed = true },
                        onShowOnboarding = { error("Show onboarding was not selected") },
                    )
                }
            }
        }

        val close = compose.onNodeWithText(context.getString(R.string.info_close))
        close.assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        val before = close.getUnclippedBoundsInRoot()
        compose.onNodeWithText(context.getString(R.string.tips_section_troubleshooting))
            .performScrollTo().assertIsDisplayed()
        close.assertIsDisplayed()
        assertEquals(before, close.getUnclippedBoundsInRoot())
        close.performTouchInput { click() }
        compose.runOnIdle { assertTrue(dismissed) }
    }

    @Test fun replayAndCloseAlignAtLargeTypeWithoutSharingAnAction() {
        var replay = 0
        var closeCount = 0
        compose.setContent {
            RegstarUiTheme(dark = true) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    TipsDialog(MaterialTheme.colorScheme, onDismiss = { closeCount++ }, onShowOnboarding = { replay++ })
                }
            }
        }
        val replayLabel = context.getString(R.string.help_show_onboarding)
        val repeated = compose.onNodeWithText(replayLabel)
        if (compose.onAllNodes(hasText(replayLabel) and hasAnyAncestor(hasScrollAction())).fetchSemanticsNodes().isNotEmpty()) {
            repeated.performScrollTo()
        }
        val close = compose.onNodeWithText(context.getString(R.string.info_close))
        val first = repeated.assertIsDisplayed().assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
        val second = close.assertIsDisplayed().assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
        assertEquals(first.left, second.left)
        assertEquals(first.right, second.right)
        assertTrue(first.bottom <= second.top)
        repeated.performClick()
        compose.runOnIdle { assertEquals(1, replay); assertEquals(0, closeCount) }
    }

    @Test fun aboutFooterKeepsCloseAnchoredWhenEachActionIsRevealed() {
        compose.setContent {
            RegstarUiTheme(dark = false) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    InfoDialog(MaterialTheme.colorScheme, onDismiss = {})
                }
            }
        }
        val close = compose.onNodeWithText(context.getString(R.string.info_close))
        val anchor = close.assertIsDisplayed().getUnclippedBoundsInRoot()
        listOf(R.string.about_support_developer, R.string.about_open_repo, R.string.about_copy_version).forEach {
            val label = context.getString(it)
            compose.onNodeWithText(label).performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            assertEquals(anchor, close.assertIsDisplayed().getUnclippedBoundsInRoot())
        }
    }

    @Test fun idleProxyDoesNotClaimAConnectionInMetrics() {
        compose.setContent {
            RegstarUiTheme(dark = true) {
                ProxyConnectionMetricsCard(
                    ui = ProxyUiMetrics(
                        serviceStatus = ProxyServiceStatus.RUNNING,
                        runtime = ProxyRuntimeMetrics(
                            running = true,
                            routeRuntime = RouteRuntimeState(selectedRoute = "direct_ws"),
                        ),
                    ),
                    showMetrics = true,
                )
            }
        }
        compose.onNodeWithText(context.getString(R.string.metrics_connected)).assertDoesNotExist()
    }

    @Test fun donateOpensOnlyTheSpecifiedExternalUrlOnClick() {
        val intents = mutableListOf<Intent>()
        var language = ""
        compose.setContent {
            val original = LocalContext.current
            language = original.resources.configuration.locales[0].language
            val recordingContext = object : ContextWrapper(original) {
                override fun startActivity(intent: Intent) {
                    intents += intent
                }
            }
            CompositionLocalProvider(LocalContext provides recordingContext) {
                RegstarUiTheme(dark = true) {
                    InfoDialog(colors = MaterialTheme.colorScheme, onDismiss = {})
                }
            }
        }

        compose.runOnIdle { assertTrue("Rendering must not open the link", intents.isEmpty()) }
        val label = if (language == "ru") "Поддержать разработчика" else "Support the developer"
        val button = compose.onNodeWithText(label)
        if (compose.onAllNodes(hasText(label) and hasAnyAncestor(hasScrollAction())).fetchSemanticsNodes().isNotEmpty()) {
            button.performScrollTo()
        }
        button.assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        compose.runOnIdle {
            val intent = intents.single()
            assertEquals(Intent.ACTION_VIEW, intent.action)
            assertEquals("https://boosty.to/regstar/donate", intent.dataString)
            assertTrue(intent.hasCategory(Intent.CATEGORY_BROWSABLE))
        }
    }
}
