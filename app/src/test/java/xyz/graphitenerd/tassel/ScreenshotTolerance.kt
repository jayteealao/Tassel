package xyz.graphitenerd.tassel

import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.InternalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.provideRoborazziContext
import org.robolectric.pluginapi.TestEnvironmentLifecyclePlugin

/**
 * Lets every screenshot golden differ from a new capture in up to [CHANGED_PIXELS] of its pixels.
 *
 * The goldens are recorded on one machine and compared on another. Linux and Windows smooth the
 * edges of text slightly differently, which changes up to 0.04% of the pixels of a screen and none
 * of them by more than a quarter of their brightness. A real change to a screen (text that moves, a
 * colour, a row, an icon) changes far more than 0.1%, so it still fails.
 *
 * Every `captureRoboImage` call without options of its own uses these. Registered in
 * `META-INF/services/org.robolectric.pluginapi.TestEnvironmentLifecyclePlugin`; Robolectric runs it
 * inside each sandbox before each test.
 */
@OptIn(ExperimentalRoborazziApi::class, InternalRoborazziApi::class)
class ScreenshotTolerance : TestEnvironmentLifecyclePlugin {
    override fun onSetupApplicationState() {
        provideRoborazziContext().setRuleOverrideRoborazziOptions(
            RoborazziOptions(
                compareOptions = RoborazziOptions.CompareOptions(changeThreshold = CHANGED_PIXELS)
            )
        )
    }

    private companion object {
        /** The share of a screenshot's pixels that may change: 0.1%. */
        const val CHANGED_PIXELS = 0.001F
    }
}
