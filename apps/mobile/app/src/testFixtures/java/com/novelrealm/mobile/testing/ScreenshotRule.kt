package com.novelrealm.mobile.testing

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import java.util.TimeZone
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.robolectric.RuntimeEnvironment

/**
 * The phone every screenshot is taken on: a 411 by 891 dp portrait screen at twice the density, in French and in the
 * light. A test class names it in its `@Config`, with [SCREENSHOT_SDK] and [ScreenshotApplication].
 */
const val SCREENSHOT_DEVICE = "fr-rFR-w411dp-h891dp-normal-long-notround-port-notnight-xhdpi-keyshidden-nonav"

/** The Android version the screenshots render on, pinned so that a new compileSdk or targetSdk moves no pixel. */
const val SCREENSHOT_SDK = 36

private const val SCREENSHOTS = "src/test/screenshots"
private const val ZONE = "Europe/Paris"
private val appearance = NrAppearance(dark = false, motion = NrMotion.Full)

/**
 * Renders a composable under Robolectric's native graphics and hands the image to Roborazzi, which records it under
 * src/test/screenshots with `recordRoborazziDebug` and compares it with `verifyRoborazziDebug`. The font scale and the
 * time zone are pinned along with the device, so that the images depend on the code only.
 */
class ScreenshotRule : TestRule {
    val compose = createAndroidComposeRule<ComponentActivity>()

    override fun apply(base: Statement, description: Description): Statement {
        val launched = compose.apply(base, description)

        return object : Statement() {
            override fun evaluate() {
                val zone = TimeZone.getDefault()
                RuntimeEnvironment.setFontScale(1f)
                TimeZone.setDefault(TimeZone.getTimeZone(ZONE))

                try {
                    launched.evaluate()
                } finally {
                    TimeZone.setDefault(zone)
                }
            }
        }
    }

    /**
     * Places [model] in the store of the activity, so that the `viewModel(factory = ...)` of a screen finds it instead
     * of building one from the container of the app. [key] is the key the screen asks with, if it gives one.
     */
    fun <T : ViewModel> provide(type: Class<T>, model: T, key: String? = null) {
        val factory = object : ViewModelProvider.Factory {
            override fun <V : ViewModel> create(modelClass: Class<V>): V = modelClass.cast(model)
        }

        val provider = ViewModelProvider(compose.activity, factory)

        if (key == null) provider[type] else provider[key, type]
    }

    /** Shows [content] in the light theme of the app, then records or compares it as `<name>.png`. */
    fun capture(name: String, ready: () -> Boolean = { true }, content: @Composable NrAppearance.() -> Unit) {
        show(content = content)
        compose.waitUntil(LOAD_TIMEOUT, ready)
        record(name)
    }

    /** Shows [content] in [theme], the light theme unless given, for a test that acts on it before [record]. */
    fun show(theme: NrAppearance = appearance, content: @Composable NrAppearance.() -> Unit) {
        compose.setContent { NovelRealmTheme(theme) { content() } }
    }

    /** Records or compares what the screen shows once idle as `<name>.png`. */
    fun record(name: String) {
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$SCREENSHOTS/$name.png")
    }

    /** Shows [content], a dialog or a sheet in a window of its own, then records or compares that window. */
    fun captureDialog(name: String, content: @Composable NrAppearance.() -> Unit) {
        show(content = content)
        compose.waitForIdle()
        compose.onAllNodes(isRoot()).onLast().captureRoboImage("$SCREENSHOTS/$name.png")
    }

    private companion object {
        const val LOAD_TIMEOUT = 5_000L
    }
}
