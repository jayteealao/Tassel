# Test and CI baseline, 2026-12-25

The state before any test is removed or changed. The ten local runs were made on 2026-12-26 at commit `4740545`. Its app, test and build files are the same as in `db20d0a`, the last commit on `master`: only documents differ. Times of day are UTC.

| Question | Answer |
|---|---|
| Full suite, 10 runs | median **72.8 s** for the test task (50.8 to 120.4 s), on a busy PC |
| CI, start to end | median **506 s** (8 min 26 s) for Android Build, **248 s** for PR Build Check |
| Failed CI runs where the app code was not wrong | **9 of 10** |
| of these, flaky or wrong tests | **5 of 10** failed runs |
| Tests that both passed and failed in the 10 runs | **1**, which failed in 3 of 10 |

## 1. How long does the full suite take?

One run is `:app:testDebugUnitTest`, forced to run again with everything already compiled: 326 tests in 56 classes. "Test task" is the time Gradle reports for that task. "Whole command" adds Gradle's own start and end.

**These times leave out the screenshots.** The suite has 47 screenshot tests, and in a plain run none of them takes a picture or compares one. 44 of them stop before they build their screen, so they pass without checking anything. The other 3, in `SearchScreenshotTest`, build the screen but take no picture. All 47 together took 0.7 to 3.2 s of a run. Only `:app:verifyRoborazziDebug` checks the pictures, and it is not in these times.

**These times are noisy.** The CPU of the whole PC was at 92 to 100 percent just before each run. It was also at 92 to 100 percent during each run, a figure that includes the suite itself. The saved files do not show which programs used it. Compare a later result only with runs made under a similar load.

| Run | Test task (s) | Whole command (s) | CPU during the run | Failed tests |
|---|---|---|---|---|
| 1 | 82.1 | 108.6 | 100% | 0 |
| 2 | 55.3 | 84.1 | 100% | 0 |
| 3 | 57.5 | 80.7 | 100% | 0 |
| 4 | 99.1 | 125.0 | 100% | 0 |
| 5 | 80.9 | 130.9 | 100% | 0 |
| 6 | 76.2 | 100.1 | 100% | 1 |
| 7 | 120.4 | 156.3 | 100% | 1 |
| 8 | 69.4 | 91.2 | 100% | 1 |
| 9 | 68.7 | 92.0 | 95% | 0 |
| 10 | 50.8 | 52.9 | 92% | 0 |
| **Median** | **72.8** | **96.1** | | |
| Lowest to highest | 50.8 to 120.4 | 52.9 to 156.3 | | |
| Standard deviation | 21.3 | 29.4 | | |

The seven runs that passed have a median of 68.7 s. Each failed run includes a 10 s timeout.

The slowest test classes, by their median over the 10 runs:

| Class | Median (s) | Lowest to highest (s) |
|---|---|---|
| FolderViewModelTest | 15.4 | 15.3 to 16.7 |
| BookmarkFormScreenTest | 5.8 | 4.1 to 12.6 |
| FolderMoveUndoTest | 5.2 | 5.1 to 5.6 |
| AccountViewModelTest | 4.0 | 1.9 to 19.7 |
| NewBookmarkFormRaceTest | 3.3 | 2.2 to 17.7 |
| ShareFolderMoveSyncTest | 3.1 | 3.0 to 3.2 |
| DeleteUndoOnceTest | 2.0 | 1.4 to 4.6 |
| FolderBottomSheetTest | 1.4 | 1.0 to 4.5 |

FolderViewModelTest, FolderMoveUndoTest and ShareFolderMoveSyncTest hardly change from run to run. That suggests they wait for a fixed time instead of computing; this was not examined.

**The screenshot check** adds 59 to 71 s in CI (section 2). It runs all the tests a second time, and this time the screenshot tests draw their screens and compare them with the saved images. It was not timed on the PC.

## 2. How long does CI take?

The last three green runs of each workflow. Wall time is from the start of the run to its last update. All step times are in seconds.

| Android Build | 51558055248 | 51558025187 | 49059020790 | Median |
|---|---|---|---|---|
| Date and branch | 12-24, `master` | 12-24, `feat/app-polish` | 12-13, `feat/design-fixes-dark-theme` | |
| **Wall time** | **506** | **482** | **587** | **506** |
| Build Project (`assembleDebug`) | 250 | 246 | 307 | 250 |
| Run unit tests (`test`) | 140 | 140 | 170 | 140 |
| Verify screenshot goldens | 59 | 60 | 71 | 60 |
| Style checks (cannot fail the build) | 19 | 19 | 25 | 19 |
| Save the Gradle cache (saved nothing, see below) | 16 | 0 | 0 | 0 |
| Check for retired libraries | 2 | 2 | 2 | 2 |
| Upload apk | 3 | 2 | 2 | 2 |

Every other Android Build step took 3 s or less.

**No Android Build run in this table saved a Gradle cache.** In 51558055248 the step tried six entries and each one failed with "Our services aren't available right now". In the two feature branch runs the cache was read-only, so nothing was tried.

| PR Build Check | 51558032435 | 49059025345 | 49046889769 | Median |
|---|---|---|---|---|
| **Wall time** | **262** | **248** | **248** | **248** |
| Build debug APK (`clean assembleDebug`) | 235 | 214 | 218 | 218 |
| Set up Android SDK | 7 | 11 | 11 | 11 |
| Upload build outputs | 3 | 4 | 2 | 3 |

Every other PR Build Check step took 4 s or less.

Work that is done twice, largest first by the time that the repeat takes:

1. **The debug build runs in both workflows.** A push to a branch with an open pull request starts both. On 12-24, commit `db20d0a` was built three times: for the branch, the pull request and `master`. The build step of PR Build Check takes 214 to 235 s.
2. **The whole suite runs twice**: in `test`, then in the screenshot step. The second run took 57, 58 and 68 s in the three Android Build runs, in the order of the table and without the start of Gradle. `test` runs only the debug variant, so no tests are repeated for other variants.
3. **The app is compiled again in the test step.** `test` ran 41 of 41 tasks from scratch, `compileDebugKotlin` included, right after `assembleDebug` had run it. Building the app again took at most 43, 41 and 58 s in the same three runs, also without the start of Gradle. In all, 67 to 88 s passed before the tests could start, but that includes the start of Gradle and compiling the tests, which is done only once. The cause was not examined.

None of these six runs had a Gradle cache: each restore failed with "Cache service responded with 400", so each started from an empty Gradle folder.

## 3. Which CI failures had no good reason?

From 2026-11-26 to 2026-12-26 there were 20 runs: 10 passed and 10 failed. **A failure had no good reason when the app code was not wrong.** The log of each failed run was read again for this document.

| Run | Date | Workflow | What failed | Group |
|---|---|---|---|---|
| 46256792301 | 11-29 | Android Build | `upload-artifact` v2 is no longer accepted; nothing ran | Workflow fault |
| 46256795616 | 11-29 | Android Build | The same fault, same commit on another branch | Workflow fault |
| 49019911676 | 12-12 | PR Build Check | A missing secret replaced `google-services.json` with an empty file | Workflow fault |
| 49019924277 | 12-12 | Android Build | NewBookmarkFormRaceTest found a real bug, fixed in `c5d72bb`; ShareSheetTest also failed, as a flake | **Good reason** |
| 49024415257 | 12-12 | Android Build | ShareSheetTest, idle close | Flaky test |
| 49024916490 | 12-12 | Android Build | ShareSheetTest, idle close (attempt 2) | Flaky test |
| 49025801802 | 12-12 | Android Build | BookmarkFormScreenTest, preview | Flaky test |
| 49043024960 | 12-12 | Android Build | 47 screenshot tests: images made on Windows, compared on Linux, at most 0.043% of pixels differ | Wrong tests |
| 49046885836 | 12-13 | Android Build | TransformRestoreTest, saved state | Flaky test |
| 51422056452 | 12-23 | Android Build | Maven Central answered 429 (too many requests) for a Robolectric file | Outside fault |

Attempt 1 of 49024916490 also failed, on a 429 from Maven Central for a Gradle plugin. So there are 11 failed attempts in 10 failed runs.

| Group | Failed runs | Failed attempts |
|---|---|---|
| Flaky tests (4) or wrong tests (1) | 5 of 10 | 5 of 11 |
| Workflow faults, fixed in the workflow files | 3 of 10 | 3 of 11 |
| Outside faults | 1 of 10 | 2 of 11 |
| **No good reason, all three groups** | **9 of 10 (90%)** | **10 of 11 (91%)** |
| No good reason, without the workflow faults | 6 of 10 (60%) | 7 of 11 (64%) |

The three workflow faults are not flakes: each fault was in a workflow file and was fixed there (`d5d24e4`, `256e929`). The flaky and wrong tests were fixed by changes to test files only (`01775b1`, `c410fc8`, `a3edd42`, `3de1b45`).

## 4. Which tests failed in some runs and passed in others?

One: `AppStateStoreTest.stored_settings_come_back_and_unkept_state_does_not`. It passed in runs 1 to 5, 9 and 10. It failed in runs 6, 7 and 8, each time with "Timed out waiting for 10000 ms" while waiting for the settings file to hold the new values. The other 325 tests passed in all 10 runs.

**Whether this is only a flaky test is not settled here.** Earlier work on this test found a possible real race in the app: a setting changed right after start-up can be lost. The cause was not proven and no fix was made. Do not delete the test as a mere flake before that is settled.
