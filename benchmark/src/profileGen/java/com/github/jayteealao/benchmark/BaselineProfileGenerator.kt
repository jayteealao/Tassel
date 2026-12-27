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
        baselineProfileRule.collect(packageName = TARGET_PACKAGE) {
            pressHome()
            startActivityAndWait()
            device.waitForIdle()

            flingList(PROFILE_FLINGS)

            val folders = checkNotNull(device.findObject(By.text("Folders"))) {
                "No Folders tab on the screen, so the profile would miss the Folders screen"
            }
            folders.click()
            device.waitForIdle()
        }
    }
}

private const val PROFILE_FLINGS = 3
