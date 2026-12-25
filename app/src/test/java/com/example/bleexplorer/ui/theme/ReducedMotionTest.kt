package com.example.bleexplorer.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SnapSpec
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** "Reduce motion" must switch off every animation that uses the theme's motion scheme. */
@RunWith(AndroidJUnit4::class)
class ReducedMotionTest {

    @get:Rule
    val compose = createComposeRule()

    /** Verifies: all specs are instant when motion is reduced. */
    @Test
    fun reducedMotionMakesEverySpecInstant() {
        assertTrue(specs(reduceMotion = true).all { it is SnapSpec })
    }

    /** Verifies: specs animate by default. */
    @Test
    fun specsAnimateByDefault() {
        assertFalse(specs(reduceMotion = false).any { it is SnapSpec })
    }

    /** Verifies: switching animations off in Android's settings has the same effect. */
    @Test
    fun systemSettingMakesEverySpecInstant() {
        val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)

        assertTrue(specs(reduceMotion = false).all { it is SnapSpec })
    }

    /** All specs of the app theme with or without reduced motion. */
    private fun specs(reduceMotion: Boolean): List<FiniteAnimationSpec<Float>> {
        var result = emptyList<FiniteAnimationSpec<Float>>()
        compose.setContent { BleExplorerTheme(reduceMotion = reduceMotion) { result = themeSpecs() } }
        compose.waitForIdle()
        return result
    }

    /** All specs of the current theme. */
    @Composable
    private fun themeSpecs(): List<FiniteAnimationSpec<Float>> = with(MaterialTheme.motionScheme) {
        listOf(
            defaultSpatialSpec(),
            fastSpatialSpec(),
            slowSpatialSpec(),
            defaultEffectsSpec(),
            fastEffectsSpec(),
            slowEffectsSpec(),
        )
    }
}
