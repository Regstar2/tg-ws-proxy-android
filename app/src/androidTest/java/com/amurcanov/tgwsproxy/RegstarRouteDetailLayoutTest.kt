package com.amurcanov.tgwsproxy

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
class RegstarRouteDetailLayoutTest {
    private val compose = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(ForegroundComposeHostRule()).around(compose)

    @Test fun compactLightAtLargeFont() = verifyCompactRoutes(false)

    @Test fun compactDarkAtLargeFont() = verifyCompactRoutes(true)

    private fun verifyCompactRoutes(dark: Boolean) {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        var manuallyResetWifi = 0
        var manuallyResetMobile = 0
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                RegstarUiTheme(dark) {
                    var wifi by remember { mutableStateOf(DefaultNetworkRoutePolicies.forType(NetworkProfileType.WIFI)) }
                    var mobile by remember { mutableStateOf(DefaultNetworkRoutePolicies.forType(NetworkProfileType.MOBILE)) }
                    Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        OrderedRoutesSettings(
                            wifiPolicy = wifi,
                            mobilePolicy = mobile,
                            onWifiPolicyChange = { wifi = it },
                            onMobilePolicyChange = { mobile = it },
                            onResetWifiPolicy = { manuallyResetWifi++ },
                            onResetMobilePolicy = { manuallyResetMobile++ },
                        )
                    }
                }
            }
        }

        val heading = compose.onNodeWithText(ctx.getString(R.string.routes_priority_heading))
        val count = compose.onNodeWithTag("routes.count")
        heading.performScrollTo()
        assertTrue(count.getUnclippedBoundsInRoot().top >= heading.getUnclippedBoundsInRoot().bottom)
        compose.onNodeWithTag("routes.tab.mobile").performScrollTo().performClick().assertIsSelected()
        val firstRoute = compose.onNodeWithTag("routes.row.cf_proxy_ws")
        firstRoute.performScrollTo()
        val handle = compose.onNodeWithTag("routes.drag.cf_proxy_ws")
        val up = compose.onNodeWithTag("routes.up.cf_proxy_ws")
        val down = compose.onNodeWithTag("routes.down.cf_proxy_ws")
        val routeTitle = compose.onNode(
            hasText(ctx.getString(R.string.route_policy_cf_proxy_ws)) and
                hasAnyAncestor(hasTestTag("routes.row.cf_proxy_ws")),
        )
        handle.assertHeightIsAtLeast(48.dp)
        up.assertHeightIsAtLeast(48.dp)
        down.assertHeightIsAtLeast(48.dp)
        assertTrue(up.getUnclippedBoundsInRoot().top >= routeTitle.getUnclippedBoundsInRoot().bottom)
        assertEquals(up.getUnclippedBoundsInRoot().top, down.getUnclippedBoundsInRoot().top)
        compose.onNodeWithTag("routes.chain").performScrollTo()
            .assertTextEquals(ctx.getString(R.string.route_policy_cf_proxy_ws))
        compose.onNodeWithTag("routes.reset").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithTag("routes.reset.confirm").performClick()
        compose.runOnIdle {
            assertEquals(0, manuallyResetWifi)
            assertEquals(1, manuallyResetMobile)
        }
    }
}
