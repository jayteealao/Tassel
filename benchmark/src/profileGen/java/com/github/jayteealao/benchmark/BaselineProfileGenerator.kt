package com.github.jayteealao.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Records the baseline profile that ships in the app: a cold start to Recents, flings over the
 * list, then the Folders tab. Run it against the non-minified "profileGen" build; the output file
 * becomes `app/src/main/baseline-prof.txt`.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val baselineProfileRule = BaselineProfileRule()

    @Test
    fun generate() {
        seedBookmarks()
        baselineProfileRule.collect(
            packageName = TARGET_PACKAGE,
            includeInStartupProfile = true,
        ) {
            pressHome()
            startActivityAndWait()
            device.waitForIdle()

            val x = device.displayWidth / 2
            val bottom = device.displayHeight * 3 / 4
            val top = device.displayHeight / 3
            repeat(PROFILE_FLINGS) {
                device.swipe(x, bottom, x, top, SWIPE_STEPS)
                device.waitForIdle()
            }

            device.findObject(By.text("Folders"))?.click()
            device.waitForIdle()
        }
    }
}

private const val PROFILE_FLINGS = 3
