package com.amurcanov.tgwsproxy

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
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
class AppSettingsSectionsTest {
    private val compose = createComposeRule()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(ForegroundComposeHostRule()).around(compose)

    private fun label(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Test fun headingsKeepTheirOrderAndRealControlsKeepTheirStateAcrossCollapse() {
        val themeChoice = mutableStateOf(false)
        val notifications = mutableStateOf(NotificationPreferences())
        val autostart = mutableStateOf(false)
        val appearanceChoiceLabel = "Fixture appearance choice"
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                RegstarUiTheme(true) {
                    Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        AppSettingsSections(
                            notificationPrefs = notifications.value,
                            onNotificationPrefsChange = { notifications.value = it },
                            autostartEnabled = autostart.value,
                            onAutostartEnabledChange = { autostart.value = it },
                        ) {
                            SettingsChoiceLine(
                                label = appearanceChoiceLabel,
                                selected = themeChoice.value,
                                onClick = { themeChoice.value = true },
                            )
                        }
                    }
                }
            }
        }

        val appearance = compose.onNodeWithText(label(R.string.section_appearance))
        val notification = compose.onNodeWithText(label(R.string.section_notifications))
        val widgets = compose.onNodeWithText(label(R.string.widget_section_title))
        val startup = compose.onNodeWithText(label(R.string.section_autostart))
        val widgetPin = compose.onNodeWithText(label(R.string.widget_pin))
        val appearanceChoice = compose.onNodeWithText(appearanceChoiceLabel)
        val metrics = compose.onNodeWithText(label(R.string.metrics_show_in_app))
        val boot = compose.onNodeWithText(label(R.string.autostart_on_boot_title))
        val systemNotifications = compose.onNodeWithText(label(R.string.open_android_notification_settings))
        val hint = compose.onNodeWithText(label(R.string.section_notifications_hint))

        compose.onAllNodes(hasClickAction()).assertCountEquals(4)
        listOf(appearance, notification, widgets, startup).forEach {
            it.assertHeightIsAtLeast(48.dp).assertHasClickAction()
        }
        assertTrue(appearance.getUnclippedBoundsInRoot().bottom <= notification.getUnclippedBoundsInRoot().top)
        val notificationToWidgets = widgets.getUnclippedBoundsInRoot().top -
            notification.getUnclippedBoundsInRoot().bottom
        assertTrue(notificationToWidgets in 0.dp..50.dp)
        assertTrue(widgets.getUnclippedBoundsInRoot().bottom <= startup.getUnclippedBoundsInRoot().top)
        listOf(appearanceChoice, metrics, boot, hint, widgetPin).forEach { it.assertDoesNotExist() }

        appearance.performClick()
        appearanceChoice.performScrollTo().performClick().assertIsSelected()
        notification.performScrollTo().performClick()
        appearanceChoice.assertExists()
        hint.assertExists()
        systemNotifications.assertExists()
        metrics.performScrollTo().assertIsOn().performClick().assertIsOff()
        notification.performScrollTo().performClick()
        metrics.assertDoesNotExist()
        appearanceChoice.assertExists()
        notification.performScrollTo().performClick()
        metrics.performScrollTo().assertIsOff()

        widgets.performScrollTo().performClick()
        widgetPin.performScrollTo().assertHasClickAction()
        widgets.performScrollTo().performClick()
        widgetPin.assertDoesNotExist()

        startup.performScrollTo().performClick()
        boot.performScrollTo().assertIsOff().performClick().assertIsOn()
        startup.performScrollTo().performClick()
        boot.assertDoesNotExist()
        startup.performScrollTo().performClick()
        boot.performScrollTo().assertIsOn()
        compose.runOnIdle {
            assertEquals(NotificationPreferences(showMetricsInApp = false), notifications.value)
            assertTrue(autostart.value)
        }
    }
}
