package com.amurcanov.tgwsproxy

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.amurcanov.tgwsproxy.diagnostics.DiagnosticsScreen
import com.amurcanov.tgwsproxy.diagnostics.DiagnosticsScreenState
import com.amurcanov.tgwsproxy.diagnostics.FrontendDiagnosticsSnapshot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RegstarAuditPresentationUiTest {
    private val compose = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(ForegroundComposeHostRule()).around(compose)

    @Test fun resetNamesTheSelectedProfileAndOnlyChangesItOnConfirmation() {
        var wifiResets = 0
        var mobileResets = 0
        compose.setContent {
            MaterialTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    OrderedRoutesSettings(
                        wifiPolicy = DefaultNetworkRoutePolicies.forType(NetworkProfileType.WIFI),
                        mobilePolicy = DefaultNetworkRoutePolicies.forType(NetworkProfileType.MOBILE),
                        onWifiPolicyChange = {},
                        onMobilePolicyChange = {},
                        onResetWifiPolicy = { wifiResets++ },
                        onResetMobilePolicy = { mobileResets++ },
                    )
                }
            }
        }

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val wifiQuestion = context.getString(
            R.string.audit_routes_reset_profile_question, context.getString(R.string.routes_wifi_tab),
        )
        val mobileQuestion = context.getString(
            R.string.audit_routes_reset_profile_question, context.getString(R.string.routes_mobile_tab),
        )
        compose.onNodeWithTag("routes.reset").performScrollTo().performClick()
        compose.onNodeWithText(wifiQuestion).assertExists()
        compose.onNodeWithText(context.getString(R.string.routes_reset_cancel)).performClick()
        compose.runOnIdle {
            assertEquals(0, wifiResets)
            assertEquals(0, mobileResets)
        }
        compose.onNodeWithTag("routes.tab.mobile").performScrollTo().performClick()
        compose.onNodeWithTag("routes.reset").performScrollTo().performClick()
        compose.onNodeWithText(mobileQuestion).assertExists()
        compose.onNodeWithText(wifiQuestion).assertDoesNotExist()
        compose.onNodeWithTag("routes.reset.confirm").performClick()
        compose.runOnIdle {
            assertEquals(0, wifiResets)
            assertEquals(1, mobileResets)
        }
    }

    @Test fun reportHintOnlyPromptsWhenLoggingIsDisabledAndTechnicalCodeIsNotShownAsStatus() {
        val persistentLogsEnabled = mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    DiagnosticsScreen(
                        state = DiagnosticsScreenState(
                            persistentLogsEnabled = persistentLogsEnabled.value,
                            frontendDiagnostics = FrontendDiagnosticsSnapshot(
                                mtProtoOutboundStatus = "OUTBOUND_UNSUPPORTED",
                            ),
                        ),
                        onCheckDirect = {},
                        onCheckWorker = {},
                        onCheckCloudflare = {},
                        onCheckNetwork = {},
                        onCheckTelegram = {},
                        onCopyReport = {},
                        onShareReport = {},
                    )
                }
            }
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val hint = context.getString(R.string.persistent_logs_description)
        compose.onNodeWithText(context.getString(R.string.diagnostic_report_title))
            .performScrollTo().performClick()
        compose.onNodeWithText(hint).assertExists()
        compose.onNodeWithText("OUTBOUND_UNSUPPORTED").assertDoesNotExist()
        compose.runOnIdle { persistentLogsEnabled.value = true }
        compose.onNodeWithText(hint).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.persistent_logs_enabled)).assertExists()
    }
}
