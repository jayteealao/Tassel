package com.github.jayteealao.benchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Frame timing while flinging through the Recents list, the screen the app opens on.
 *
 * The flings are plain screen swipes over the middle of the window, so the app needs no test tags.
 * The run installs the app fresh, so the test first saves [SEED_URLS] through the app's own share
 * entry: the list must be longer than the screen for a fling to draw frames.
 */
@RunWith(AndroidJUnit4::class)
class RecentsScrollBenchmark {
    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun scrollRecents() {
        seedBookmarks()
        measureScroll()
    }

    private fun measureScroll() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(),
        iterations = ITERATIONS,
        startupMode = StartupMode.WARM,
        setupBlock = {
            pressHome()
            startActivityAndWait()
            device.waitForIdle()
        },
    ) {
        flingList(FLINGS)
    }
}

/** Flings [times] through the list in the middle of the window. */
internal fun MacrobenchmarkScope.flingList(times: Int) {
    val x = device.displayWidth / 2
    val bottom = device.displayHeight * 3 / 4
    val top = device.displayHeight / 3
    repeat(times) {
        device.swipe(x, bottom, x, top, SWIPE_STEPS)
        device.waitForIdle()
    }
}

/**
 * Saves [SEED_URLS] through the app's own share entry, so Recents is longer than the screen. Also
 * used by the baseline profile generator.
 */
internal fun seedBookmarks() {
    val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    SEED_URLS.forEach { url ->
        device.executeShellCommand(
            "am start -a android.intent.action.SEND -t text/plain " +
                "--es android.intent.extra.TEXT $url -n $TARGET_PACKAGE/.IntentActivity",
        )
        Thread.sleep(SEED_PAUSE_MS)
    }
    // The share sheet closes itself a few seconds after the last save.
    Thread.sleep(SHARE_SHEET_CLOSE_MS)
}

private const val FLINGS = 5
private const val SEED_PAUSE_MS = 8_000L
private const val SHARE_SHEET_CLOSE_MS = 12_000L

private val SEED_URLS = listOf(
    "https://developer.android.com/topic/architecture",
    "https://developer.android.com/training/data-storage/room",
    "https://developer.android.com/guide/navigation",
    "https://developer.android.com/develop/ui/compose/lists",
    "https://developer.android.com/build",
    "https://kotlinlang.org/docs/coroutines-overview.html",
    "https://kotlinlang.org/docs/flow.html",
    "https://kotlinlang.org/docs/null-safety.html",
    "https://github.com/google/dagger",
    "https://github.com/coil-kt/coil",
    "https://github.com/square/okhttp",
    "https://github.com/square/retrofit",
    "https://github.com/Kotlin/kotlinx.serialization",
    "https://github.com/android/nowinandroid",
    "https://github.com/android/compose-samples",
    "https://github.com/android/architecture-samples",
    "https://m3.material.io/components",
    "https://gradle.org/releases",
)

// Few steps make a fast swipe, which the list turns into a fling.
private const val SWIPE_STEPS = 5
