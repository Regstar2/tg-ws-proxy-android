package com.amurcanov.tgwsproxy

import android.animation.ValueAnimator
import android.view.Window
import android.view.animation.AnimationUtils
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.window.DialogWindowProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RegstarSupportWindowMotionTest {
    private val compose = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(ForegroundComposeHostRule()).around(compose)

    @Test fun supportWindowUsesTwoHundredInAndOneHundredTwentyOut() {
        assertWindowAnimationDuration(R.style.RegstarSupportWindowMotion, 200L, 120L)
        assertWindowAnimationDuration(R.style.RegstarSupportWindowNoMotion, 0L, 0L)
    }

    @Test fun supportDialogueWindowRespectsSystemAnimatorSetting() {
        var window: Window? = null
        compose.setContent {
            MaterialTheme {
                RegstarSupportDialog(
                    colors = MaterialTheme.colorScheme,
                    title = "Support",
                    onDismissRequest = {},
                    actions = {},
                    animateWindow = true,
                ) {
                    window = (LocalView.current.parent as? DialogWindowProvider)?.window
                    Text("Support content")
                }
            }
        }
        compose.runOnIdle {
            val expected = if (ValueAnimator.areAnimatorsEnabled()) R.style.RegstarSupportWindowMotion
            else R.style.RegstarSupportWindowNoMotion
            assertEquals(expected, requireNotNull(window).attributes.windowAnimations)
        }
    }

    private fun assertWindowAnimationDuration(style: Int, expectedEnter: Long, expectedExit: Long) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val animations = context.obtainStyledAttributes(
            style,
            intArrayOf(android.R.attr.windowEnterAnimation, android.R.attr.windowExitAnimation),
        )
        try {
            assertEquals(expectedEnter, AnimationUtils.loadAnimation(context, animations.getResourceId(0, 0)).duration)
            assertEquals(expectedExit, AnimationUtils.loadAnimation(context, animations.getResourceId(1, 0)).duration)
        } finally {
            animations.recycle()
        }
    }
}
