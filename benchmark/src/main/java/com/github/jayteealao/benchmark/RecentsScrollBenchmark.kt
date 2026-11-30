package com.github.jayteealao.benchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Frame timing while flinging through the Recents list, the screen the app opens on.
 *
 * The flings are plain screen swipes over the middle of the window, so the app needs no test tags.
 */
@RunWith(AndroidJUnit4::class)
class RecentsScrollBenchmark {
    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun scrollRecents() = benchmarkRule.measureRepeated(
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
        val x = device.displayWidth / 2
        val bottom = device.displayHeight * 3 / 4
        val top = device.displayHeight / 3
        repeat(FLINGS) {
            device.swipe(x, bottom, x, top, SWIPE_STEPS)
            device.waitForIdle()
        }
    }
}

private const val FLINGS = 5

// Few steps make a fast swipe, which the list turns into a fling.
private const val SWIPE_STEPS = 5
