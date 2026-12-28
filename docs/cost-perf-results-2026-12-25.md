# Cost and speed results, 2026-12-25

**All 20 ideas that survived the check are built, and none was taken out.** So is one more, PER-1, which a review found. Tassel still costs nothing, so the gains are speed, a smaller app and shorter CI runs.

- **Saving:** a new link is stored when you tap Save, not after its page has answered.
- **App size:** the release APK built on this PC went from 10,640,027 to 9,812,190 bytes in the last four size steps. 148,595 of those 827,837 bytes are a local file that CI builds never had. With the later code of C20 and PER-1 it is 9,828,574 bytes.
- **CI:** an Android Build run took 506 s in the middle of its range before, measured over three green runs. Pushes 7 to 11 took 149 to 202 s. Part of that comes from work outside this list: the style checks, 19 s, now run in a job beside the build.
- **Two things got worse.** The Undo of a large delete in Recents takes 3.4 ms in place of 1.7 ms (C15), because it now checks more. And sites that refused the old kind of request now send their whole page (C18).

**Nothing was timed on a phone.** The times come from tests on a PC with made-up data, and the clock of C20 is simulated.

## 1. What were the numbers before and after, and which commit holds each fix?

The ideas and the doubts about each are in [cost-perf-ideas-2026-12-25.md](cost-perf-ideas-2026-12-25.md). Seven of the 20 waited there for a yes, because they touch sign-in, the cloud copy, the database tables or deleting: C01, C04, C06, C07, C14, C15 and C20. The owner said yes to them on 27 December 2026, before they were built.

| Idea | Commit | Before | After | To know |
|---|---|---|---|---|
| **C01** Indexes for the date and the id | `48292b3` | First page of Recents with 5,000 bookmarks reads 5,000 rows | 60 rows | Worked out from the query plan. With 500 bookmarks no time was won: three of the four queries measured slower, by less than 0.3 ms, which the notes put down to other load on the PC. |
| **C04** Store a download in batches | `c70451f` | 5,355 transactions for 5,000 bookmarks, 817 ms | 84, 418 ms |  |
| **C06** Drop the server count that was only logged | `291beda` | 2 server queries for the bookmarks of a sign-in | 1 | A clean-up. It saves no money and no waiting. |
| **C07** Convert downloaded bookmarks off the main thread | `c70451f` | On the main thread | On a background thread | Dropped frames can only be seen on a phone. |
| **C14** Delete and restore a selection in a folder in one go | `308789c` | Delete 119 ms, Undo 213.5 ms (200 of 1,000 bookmarks) | 4.2 ms and 5.1 ms |  |
| **C15** Delete by link in Recents and collections | `308789c` | Deleting 200 of 1,000 in Recents takes 200 write statements, its Undo 1.7 ms | 2 write statements, Undo 3.4 ms | **The Undo got slower**, by less than 2 ms: it now also checks which folders still exist and which links were saved again. The delete took 7.4 ms before and 4.9 ms after, but the single times overlap, so no gain in time is shown. Collections use the same code and were not measured. |
| **C18** Download each page once for its preview | `15709f2` | 2 requests, 1,200,962 bytes, 441 ms for a page of 600 KB | 1 request, 600,481 bytes, 273 ms | This is the kindest page of the ten. Where the server sent only the part it was asked for, the data falls by 5 %. **A site that refused the old request now sends its whole page**, 600,481 bytes in place of 32,769, and in return the site name and type are no longer missing. The time fell for all three. |
| **C20** Save a new bookmark first, fetch its details later | `09c0130` | Stored 5,000 ms after the tap, when the page takes 5 s | 0 ms | Simulated clock. Nothing changes when the preview is in before you tap Save. The form now gives up on a page after 10 s. If the app is closed before the page answers, the bookmark stays without its title until you save the link again; before, nothing was saved then. |
| **C24** Remove WorkManager | `bb6d5af`, `f379c23` | Release APK 10,698,492 bytes | 10,590,811 | Also 4 services, 3 receivers and 2 permissions less. |
| **C25** Keep the tracing library out of the release app | `fe506df` | 5 start-up helpers, 7 receivers, APK 9,878,489 bytes | 3, 3, 9,812,190 | No faster start is claimed. |
| **C27** Drop library translations | `43e158c` | 86 locales, APK 10,253,081 bytes | 0, 9,878,489 | Screen-reader labels of the libraries are English for everybody now. |
| **C28** Leave .proto files out of the app | `d2cdfe3` | 92 files, APK 10,491,432 bytes | 0, 10,253,081 |  |
| **C29** Keep an unused local file out of local builds | `4149dbe` | File in the APK, release 10,640,027 bytes | Not in it, 10,491,432 | Only for builds on a PC that has the file. CI never had it. |
| **C31** Make the Gradle cache work in CI | `02e7dea` | 0 of 59 tasks from the cache, in the first push, with an empty cache | 25 of 59, in the 8th | The same Gradle call. On master the cache never worked: 0 of 44 tasks. |
| **C32** Run the tests once per CI build | `3b0cb0a` | 652 passed lines in the log: 326 tests, twice | 332 tests, once | The number of tests is that of the first push. |
| **C33** Stop compiling the app twice in one CI job | `8175d6d`, `7cbe090` | `compileDebugKotlin` ran 2 times | 1 time | Mended by leaving out `--scan` and by one Gradle call in place of three. |
| **C34** Build each pull request commit once | `db13162` | 2 builds for a commit of a pull request | 1 | The short check now runs only when started by hand. |
| **C38** Give CI jobs a time limit | `d2b2032` | A hang could last 360 minutes | 25 minutes, 40 for a release | A guard: it saves nothing on a normal day. |
| **C44** Mend the five tests that always wait their full time | `a10adcc` | 5.02, 5.01, 5.04, 5.02 and 3.04 s | 0.075 s at most for any test of those three classes, in one run | A wait that never comes true now fails. |
| **C46** Let the edit form race test stop early when it fails | `fe5f848` | About 50 minutes, worked out from 29 forms | 33 s | A good run takes as long as before (5.9 and 6.3 s). |
| **PER-1** Do not ask twice for a page that gives no preview | `421f9c2` | 2 requests, 400,000 bytes for a PDF | 1 request, 200,000 bytes | Found by a review after C18, so it is not in the list of ideas. A page that fails by chance gets no second try any more. |

The numbers behind the table are in [cost-perf-numbers](cost-perf-numbers), one file for each idea, with the single times of each round. C01 has only medians of 50 runs. C06, C31 to C34, C38 and C44 have no file: their proof is in the logs and files that section 2 names.

## 2. What was measured, and with which command?

Each measurement used the same steps before and after. Each file names the two commits that were compared. For most, that is the commit just before the fix and the fix itself. The exceptions:

- **C01, C04 and C07:** before is `286ce5b`, two commits before `c70451f`, and the after numbers were taken just before the last tidying of `c70451f`.
- **C20:** before is `bc0e8f6`, two commits before the fix. One private field of the old form was made settable for that run.
- **C44:** before is the baseline of 26 December, after is `09c0130`, a later commit than the fix.
- **CI:** before is the last run on master before this work, except where the table says otherwise.

| Idea | Command |
|---|---|
| C01, C04, C07 | `./gradlew :app:testDebugUnitTest --tests <probe>` with one temporary probe, the same on both commits: 500 and 5,000 made-up bookmarks, and a stand-in for the cloud. Rows from `EXPLAIN QUERY PLAN`. |
| C06 | `git show 291beda`, and a search for `count(` in `StorageServiceImpl.kt` |
| C14, C15 | The same kind of probe: 200 of 1,000 made-up bookmarks, median of five rounds |
| C18, PER-1 | The same kind of probe, with ten made-up pages from a server on this PC that waits 200 ms before each answer, median of five rounds |
| C20 | A test with a made-up page that takes 5 s and a simulated clock |
| C24, C25, C27, C28 | `./gradlew :app:assembleRelease -x :app:uploadCrashlyticsMappingFileRelease`, then the size of the APK, its list of files, and `apkanalyzer manifest print` |
| C29 | `./gradlew :app:packageDebug --rerun :app:packageRelease --rerun` with the same exclusion, then the names from `unzip -l` |
| C31, C32, C33 | `gh run view <run> --log`: run 51558055248 before; 52080032935 (C32, C33) after. For C31, 52080032935 is the first push and 52170910731 the 8th |
| C34 | `gh run list --commit <commit>` |
| C38 | The `timeout-minutes` lines of the three workflow files |
| C44 | The times in `app/build/test-results/testDebugUnitTest` |
| C46 | `./gradlew :app:testDebugUnitTest --rerun --tests '*NewBookmarkFormRaceTest'` in a scratch copy where the form was broken on purpose |

The probes were temporary and are not in the repo. For C01, C04, C07, C14, C15, C18, C20 and PER-1 a test in the suite keeps the gain; the number file names it.

## 3. Did any fix not improve its number?

No fix was taken out. Four need a remark:

- **C15:** the delete needs far fewer writes, but no gain in time is shown, and its Undo got slower.
- **C01:** with 500 bookmarks the times are no better. The gain is in the rows that are read, and it grows with the library.
- **C06 and C38** save no time. One is a clean-up, the other a guard against a run that hangs.

## 4. How long does CI take now?

| Push | Android Build |
|---|---|
| Before this work, the middle of the runs | 506 s |
| 1st, with an empty cache | 439 s |
| 2nd | 147 s |
| 3rd, few changes | 75 s |
| 4th, the cloud sync | 219 s |
| 5th, 76 s of it to set up the machine | 335 s |
| 6th | 251 s |
| 7th | 181 s |
| 8th | 189 s |
| 9th, with C20 | 202 s |
| 10th, faster tests: one test failed | 162 s, red |
| 11th, that test mended | 149 s |

The times differ with what a push changes, because the cache spares the rest. A first run after 7 days without one starts with an empty cache again.

## 5. Limits

- Not verified: any time on a phone, on a real network or with the real cloud.
- The release app of `68c651a`, with every change on this page, was started in android-simulator without a network and signed out: saving a link, Recents, Folders, Search and Settings worked ([release-run.json](cost-perf-numbers/release-run.json)). Sign-in and sync were not tried in a release build.
- Debug builds, and so the unit tests, now use slightly newer versions of three libraries than the release app (C25).
- The setting of C29 replaces a list that is built into the Android Gradle Plugin. Compare it again when the plugin is updated.
