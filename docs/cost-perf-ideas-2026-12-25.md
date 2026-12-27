# Cost and speed ideas, 2026-12-25

**Tassel costs you nothing today, and no idea here would save money.** The gains are speed, a smaller app and shorter CI runs. The results are in [cost-perf-results-2026-12-25.md](cost-perf-results-2026-12-25.md).

- 46 ideas were checked. A separate agent tried to prove each one wrong: **20 survived, 25 fell, 1 is unsure** and so is not built.
- 13 of the 20 can start now. **7 wait for you**, because they touch sign-in, the cloud copy, the database tables or deleting ([section 4](#4-which-surviving-ideas-touch-billing-auth-migrations-or-deleting-data-and-so-wait-for-the-person)).
- **Do C29 first.** A local file is packed into local builds, although no code uses it.
- The largest gain that you will notice is in CI. C32, C33 and C44 together take an estimated 2 minutes off an Android Build run of 8 min 26 s.

Line numbers are those of the committed code (`9554b73`). Your uncommitted edits move the lines of `android_build.yml` after line 7 and of `pr_check.yml` after line 15 down by 5.

## 1. What do the providers show about usage and cost, and what could not be read?

I read the use of both providers again on 26 December, for the 30 days before, with calls that only read. The exact Firebase figures are kept out of this page, because the repo is public.

**Firebase: use is far below the free limits, so there is nothing to save.**

| What | Free limit | Use |
|---|---|---|
| Firestore reads | 50,000 a day | Far below the limit |
| Firestore writes | 20,000 a day | Far below the limit |
| Firestore deletes | 20,000 a day | Far below the limit |
| Firestore storage | 1 GiB | Far below the limit |

So an idea that only lowers the number of reads, writes or stored bytes saves no money.

**GitHub: a public repo on standard machines, so CI minutes are free.**

| What | Last 30 days |
|---|---|
| Runs | 20: Android Build 3 passed and 9 failed, PR Build Check 7 passed and 1 failed |
| Machine time | 110.8 minutes in 21 jobs. PR Build Check used 33.4 of them |
| Stored files | 5 files, 155.6 MB |
| Gradle cache | Empty: 0 entries |

**What could not be read:**

| What | Why |
|---|---|
| GitHub's own billing report and your plan | The login on this PC lacks the "user" permission. I did not change that. The minutes above come from start and end times. |
| Whether stored files of a public repo count towards your 500 MB | GitHub's billing pages do not say it clearly |
| Firestore download volume (free: 10 GiB a month) | No metric shows it |
| Firebase file storage | Nobody listed files, because they could be user data. The app has no storage library, so it does not use this service. |
| Some other Google Cloud services | The login could not read them |
| Numbers of users, analytics events, crashes and performance traces | Not in the metrics that could be read. User records were left alone on purpose. |
| Costs elsewhere, such as Google Play or a domain | The repo and these two accounts cannot show them |

## 2. Where does the code make repeated database trips, fetch more than it uses, miss a cache, send large payloads, write noisy logs or run jobs that nobody needs?

| Sort | Answer | Survived | Fell |
|---|---|---|---|
| Repeated database trips | **Yes.** The table is scanned once for each deleted or looked-up bookmark, and a sign-in stores bookmarks one by one. | C01, C04, C14, C15 | C02, C03, C10, C11, C13, C16, C17, C23 |
| Fetches more than it uses | **Yes.** A count that is only logged, and each web page twice for one preview. | C06, C18 | C05, C12 |
| Misses a cache | **Yes, in CI:** the Gradle cache has not worked in any run that was read. In the app, no miss was worth mending. | C31 | C19, C21, C41 |
| Sends large payloads | **Yes, the app file itself:** unused libraries, translations and text files. The uploads to the cloud are small. | C24, C25, C27, C28, C29 | C08, C26, C30, C42 |
| Writes noisy logs | **None worth a change.** The app has 13 log lines: 9 report a fault, and 1 of the other 4 is never called. The CI log is long but costs nothing. | none | C40 |
| Runs jobs that nobody needs | **Yes, in CI:** the tests run twice, the app is compiled twice, and each pull request is built twice. The app itself runs no background job. | C32, C33, C34 | C35, C36, C37, C39 |

Nine ideas fit none of these sorts. They are about other waits: C07, C20, C38, C44 and C46 survived; C09, C22 and C45 fell; C43 is unsure.

## 3. How did the separate agent try to prove each idea wrong, and which ideas survived?

For each idea an agent that had not proposed it looked for the strongest reason not to build it. It asked: is the problem real, is the gain large enough to notice, what would break, and is there a smaller change?

- It opened the app code, and the code of the libraries that the idea relies on.
- It timed the database queries on made-up bookmarks, with SQLite on this PC.
- It measured a release APK and read the logs of real CI runs.
- It asked 8 public web pages for their first 32 KB, once as the app does and once in the right form.
- It could not use a phone, and it did not build any change. So no gain on a phone is proven.

I then opened the code of all 20 survivors and repeated the cheap measurements. Section 5 gives my numbers.

### The 20 that survived

| Idea | Evidence | Strongest case against it | Verdict |
|---|---|---|---|
| **C01** Add database indexes for date and id | `Bookmark.kt:17`, `BookmarkDao.kt:41, 80` | With 500 bookmarks nobody notices: each query takes well under 1 ms on a PC. It also needs a migration of real user data. | **Survived.** The whole table is read for each page of Recents and each lookup by id, and an index ends that. It counts only for people with thousands of bookmarks. Add the date and id indexes only; the folder index is good enough. |
| **C04** Store downloaded bookmarks in batches | `BookmarkRepository.kt:138, 141, 143` | It runs only at sign-in, in the background, so nobody waits for it. A batch that reads the local rows once, before it starts, could overwrite a bookmark that you move during the download. | **Survived.** The work is real, and one read and one write per batch, in the same transaction, closes that gap. Leave the folders as they are. |
| **C06** Drop the server count that is only logged | `StorageServiceImpl.kt:108, 110` | Nobody would notice: it saves no money and no waiting, because the count runs beside the download. | **Survived.** Nothing reads the answer. It is a clean-up, not a speed gain. |
| **C07** Convert downloaded bookmarks off the main thread | `StorageServiceImpl.kt:115, 116` | It happens once per sign-in. With 100 to 1,000 bookmarks the stall may be a few frames or none, and only a phone can show it. | **Survived.** The conversion does run on the thread that draws the screen, and it grows with the collection. Change the bookmarks only; there are few folders. |
| **C14** Delete and restore a selection in a folder in one go | `FolderViewModel.kt:321, 322, 323, 357` | Large deletes are rare and run in the background. Undo becomes all or nothing: one bad row would stop all of them from coming back. | **Survived.** Each selected bookmark costs a scan of the whole table plus its own write. The calls that do it in one go already exist. |
| **C15** Delete by link, not by id, in Recents and collections | `BookmarkViewModel.kt:234, 235`, `SmartCollectionViewModel.kt:134` | With 500 to 1,000 bookmarks the gain is a few milliseconds. | **Survived.** The rows are already loaded, and the link is the key of the table. Two small edits, no migration. |
| **C18** Download each page once for its preview | `OpenGraphunfurlExtension.kt:17, 19, 54` | Sites that ignore the request for "only the first part" still send the whole page. With the 32 KB limit of the library, a page that names its type late would lose it, and the Videos collection needs that type. | **Survived**, with the change as proposed, 32 KB limit included. Each preview really downloads the page twice. The author of this list dropped the limit afterwards, after a review: the one download that stays must read the whole page (see [section 5](#c18-one-download-of-the-whole-page)). In the 8 pages tried, all tags stood in the first 25 KB of each page that answered with HTML, but 8 pages do not speak for all. |
| **C20** Save a new bookmark first, fetch its details later | `NewBookmarkViewModel.kt:302, 303, 319` | The wait exists only when you tap Save before the preview is ready. A later write can collide with an edit, a move or a delete. | **Survived.** Pasting a link and tapping Save is normal use, and nothing is stored until the page has answered. The share card already saves first. |
| **C24** Remove the unused WorkManager libraries | `app/build.gradle:197, 198, 228, 229`, `worker.kt:41`, `AndroidManifest.xml:74` | The gain is under 1% of the APK, nothing starts faster, and you may want background sync later. | **Survived.** No worker exists. Its only use is a constant that nothing reads. |
| **C25** Keep the tracing library out of the release app | `app/build.gradle:173` | The time saved at start is a few milliseconds at most and cannot be shown without a phone. | **Survived.** The release app starts two helpers that only trace recording needs. One of its receivers is open to every other app. |
| **C27** Drop library translations | `app/build.gradle:46` | It saves about 3.5% of a download and no time. Screen-reader labels of libraries become English for everybody. A later translation of the app would be dropped without a warning. | **Survived.** The app itself has English text only. Put a comment beside the line for the day you translate it. |
| **C28** Leave .proto files out of the app | `app/build.gradle:133` | It saves only about 2% of the APK. A library that loads such a file while running would break. | **Survived.** No path to such a file was found in the release code. |
| **C29** Keep an unused local file out of local builds | `app/build.gradle:46`, `.gitignore:20` | As a size idea it is weak, because CI builds do not have the file. The setting also replaces the built-in ignore list instead of adding to it. | **Survived.** No code uses the file. Write the built-in list plus the file name. |
| **C31** Make the Gradle cache work in CI | `android_build.yml:22`, `pr_check.yml:34`, `manual-release.yml:35` | Only master fills the cache, and GitHub removes entries that nobody used for 7 days. Replayed on the last 20 runs, only 3 would have gained. | **Survived.** The cache is dead: the pinned version talks to a service that GitHub has closed. Version 5 mends it. |
| **C32** Run the tests once per CI build | `android_build.yml:47, 52` | Two steps tell you at once whether logic or pixels broke. The first step also covers modules that get tests later. | **Survived.** A failed screenshot still fails under its own name. One Gradle call with both tasks keeps later modules covered. |
| **C33** Stop compiling the app twice in one CI job | `android_build.yml:44` | The cause is likely but not proven: the second call also asks for other tasks. | **Survived.** A closed Gradle issue describes exactly this effect of `--scan`, and the scan is never published. If the log does not change, undo it. |
| **C34** Build each pull request commit once | `android_build.yml:3`, `pr_check.yml:4` | It shortens no wait: both checks start together, and the one that stays is the longer one. | **Survived.** The short check only repeats a part of the long one. Take away only the pull request trigger of PR Build Check. A pull request from a fork then gets no check. |
| **C38** Give CI jobs a time limit | `android_build.yml:9`, `pr_check.yml:17`, `manual-release.yml:17` | No run has hung, so it saves nothing on a normal day. | **Survived.** It is a guard: the limit today is 6 hours. PR Build Check also needs a limit on its build step, or it could report "Build Successful" after a hang. |
| **C44** Mend the five tests that always wait their full time | `FolderViewModelTest.kt:344`, `FolderMoveUndoTest.kt:183`, `ShareFolderMoveSyncTest.kt:75` | The test list already plans it, so it adds nothing once that is done. | **Survived.** The waiting time is real and measured. Do it once, as the test list says. |
| **C46** Let the edit form race test stop early when it fails | `NewBookmarkFormRaceTest.kt:75, 83` | The 50 minutes was never seen: the one real failure took 73 s. The full list of misses was useful then. | **Survived.** A total break would still wait 300 times 10 s. Stop after three misses, and say in the message how many forms were opened. |

### The 25 that fell

A real problem can still fall here, when the gain is too small or the change does harm.

| Idea | Evidence | Strongest case against it | Verdict |
|---|---|---|---|
| **C02** Run one shared upload after moves | `BookmarkRepository.kt:262`, `FolderViewModel.kt:304`, `FolderMoves.kt:66` | Use is far below the free limits, so there is no bill to lower. An ordinary move starts one upload only. | Fell |
| **C03** Mark a batch of uploaded bookmarks in one write | `BookmarkRepository.kt:97, 100` | The database library already merges the refreshes. One failed upload would leave the whole batch marked as not uploaded. The real fault here is bug 5 of the slop audit. | Fell |
| **C05** Download only what changed since the last sync | `StorageServiceImpl.kt:112, 127`, `AccountViewModel.kt:71` | Use is far below the free limits, so it saves no money. The change could miss bookmarks after a change of account or beside an older app version. | Fell |
| **C08** Do not upload a shared link that did not change | `ShareViewModel.kt:171` | The "already uploaded" mark is not reliable, and today's extra upload repairs old cloud copies. The writes that would go are free. | Fell |
| **C09** Create Firestore only at the first cloud call | `StorageServiceImpl.kt:23`, `NetworkModule.kt:22` | Firestore already delays its costly part until the first use. For signed-in people nothing changes. | Fell |
| **C10** Get the four collection counts from one query | `BookmarkRepository.kt:221`, `BookmarkDao.kt:88` | One query still reads the whole table. It saves about half a millisecond with 5,000 bookmarks, in the background. | Fell |
| **C11** Stop the queries of hidden folder levels | `FolderViewModel.kt:134` | It adds a full read each time you come back from a link after 5 s, and the list can flash and lose its place. | Fell |
| **C12** Load the bookmarks of a folder in pages | `BookmarkDao.kt:71`, `FolderViewModel.kt:121` | The database still sorts the whole folder for each page. With 500 bookmarks the gain is about 0.1 ms, for a large rewrite of the screen. | Fell |
| **C13** Select all from the rows in memory | `FolderViewModel.kt:268` | It is one short read per tap: about 1.3 ms for 500 bookmarks. Taken while the list loads, the selection would be empty. | Fell |
| **C16** Stop a search that is no longer on screen | `BookmarkViewModel.kt:105, 129` | Each return to the search would then wait 250 ms and search again. The saving is about 3 ms per change with 5,000 bookmarks. | Fell |
| **C17** Read the folder names once per search session | `BookmarkViewModel.kt:91` | Reading 100 folders takes about 0.05 ms. What is real is bug 21 of the slop audit, a wrong folder name. | Fell |
| **C19** Share one link previewer across the app | `LinkPreviewer.kt:25`, `NewBookmarkViewModel.kt:73` | A different link never hits the shared cache. A link that failed once would stay without a preview for up to 24 hours. | Fell |
| **C21** Keep one preview fetch per link in the form | `NewBookmarkViewModel.kt:215` | After a rotation the library answers from its memory. Cancelling makes it remember "no preview" for that link. What is real is bug 13 of the slop audit. | Fell |
| **C22** Draw only the visible rows of the folder sheet | `FolderBottomSheet.kt:359` | The sheet shows one folder level with light rows. Nobody is known to have hundreds of folders in one level. | Fell |
| **C23** Read the path of a folder in one query | `FolderSheetModel.kt:31`, `FolderMoves.kt:69, 81` | Six lookups by key take about a millisecond (an estimate). The one query must rebuild several safety rules. | Fell |
| **C26** Leave Intel processor code out of the release app | `app/build.gradle:76` | No release exists, so nobody gains. The same setting would also cut Intel Chromebooks off from a store version. | Fell |
| **C30** Replace the full icon library with copied icons | `app/build.gradle:171` | The build does not wait for that step. The release already drops the unused icons, and a badly copied icon can pass the screenshot check. | Fell |
| **C35** Drop useless steps of PR Build Check | `pr_check.yml:41, 90, 163` | At most 7 to 13 s of a check that runs beside a longer one. With C34 the check no longer runs on pull requests. | Fell |
| **C36** Skip CI when only documents change | `android_build.yml:3`, `pr_check.yml:3` | It would have skipped none of the last 20 runs, because each push that could be compared also changed code. Write `[skip ci]` in the rare commit that needs it. | Fell |
| **C37** Run the style checks on demand | `android_build.yml:66` | The step ran in 3 of 12 builds, 63 s in 30 days. A weekly run would use more than that. | Fell |
| **C39** Keep CI files for days, not months | `android_build.yml:54, 70` | It saves about 2 s per green push and no money that could be found. The pictures of a failed screenshot check would be gone sooner. | Fell |
| **C40** Log only failed and skipped tests | `app/build.gradle:266, 267` | It saves no time and throws away the only copy of test warnings that CI keeps. | Fell |
| **C41** Ask Google's repository only for Google's libraries | `settings.gradle:3, 12` | It saves an estimated 2 to 5 s, while the same phase varies by about 70 s between runs. C31 removes most of the cause. | Fell |
| **C42** Give the app its own small resource class | `gradle.properties:7` | The app has no library modules, so the slow case does not occur. The line may go as tidying. | Fell |
| **C45** Run the unit tests in two processes | `app/build.gradle:263` | Most of the gain is the waiting that C44 removes. More load can make the known unsteady test fail more often. | Fell |

### The one that is unsure

| Idea | Evidence | Strongest case against it | Verdict |
|---|---|---|---|
| **C43** Skip Firebase Performance rewriting in debug builds | `app/build.gradle:8, 86` | The gain is not proven: on a PC the result is already kept between builds, and in CI other work runs at the same time. | **Unsure**, not built |

Seven more findings were left out before this check. Three need a phone or a mended style check first, three are settled in the [test list](test-verdicts-2026-12-25.md), and one is an unsteady test, not a waste.

## 4. Which surviving ideas touch billing, auth, migrations or deleting data and so wait for the person?

**Seven wait for you. None touches billing.** I used your rule, not the mark that the research gave: it had marked only C01, C14 and C15.

| Idea | Touches | Why it waits |
|---|---|---|
| C01 | Database tables | New indexes need a migration of real user data |
| C04 | Sign-in, cloud copy | It rewrites how the downloaded bookmarks are stored. A mistake can overwrite a local change. |
| C06 | Sign-in, cloud copy | It removes a call to the cloud from the sign-in download. The risk is almost none, but the slop audit lets the same lines wait (`S081`), and one rule must hold for both. |
| C07 | Sign-in, cloud copy | It changes on which thread the downloaded bookmarks arrive |
| C14 | Deleting | It changes the delete of a selection in a folder, and its Undo |
| C15 | Deleting | It changes which delete runs in Recents and in collections |
| C20 | Cloud copy | The upload of a new bookmark moves to after the page details. If the app is closed in between, the bookmark is only on the phone until a later upload. The research had not marked this. |

**What I recommend:** say yes to C15 and C14, which give the most. Decide C04, C06 and C07 as one change, together with bugs 4, 6 and 7 of the [slop audit](slop-audit-2026-12-25.md), which sit in the same download. Decide C20 together with bug 9. Leave C01 for last: C14 and C15 already take away the slowest scans without a migration.

The other 13 do not touch these areas. Two of them still hold a small question:

- **C34:** PR Build Check is the only thing that writes a result on the pull request. The slop audit asks if you still want that comment (`S255`). If you do, do not build C34.
- **C31:** use version 5 of the cache action. From version 6 on, you accept separate terms of use for its closed cache part.

## 5. What to build, in which order, and how to measure it

Every "before" is measured or read from the code. Every "after" is what to expect, not a result. All of it can be measured without a phone or an emulator.

### Can start now

| Step | Idea | Before | After | How to measure |
|---|---|---|---|---|
| 1 | C29 | A local file that no code uses is packed into local builds | The file is gone | `unzip -l` on a local build |
| 2 | C44 | Five tests take 5.02, 5.01, 5.04, 5.02 and 3.04 s | Each under 1 to 2 s, about 23 s less per run of the tests | Times in the test result files |
| 3 | C46 | A total break waits up to 50 minutes (worked out: 300 × 10 s) | About 30 s | Break the form in a scratch copy and run this test. A good run must take as long as now (2.2 s in the last one). |
| 4 | C32 | 652 passed lines in a CI log: 326 tests, twice. The second run takes 59 to 71 s. | 326 lines, about one run less | Count the lines in the CI log. How to build it: see [below](#c32-one-step-and-no-lost-test-task). |
| 5 | C33 | The test step repeats 41 of 41 tasks | Most tasks "up-to-date", an estimated 35 to 60 s less | The line "N executed, M up-to-date" in the log. Commit it apart from C32. |
| 6 | C34 | 3 runs for commit `db20d0a` | 2 runs | `gh run list`, runs per commit |
| 7 | C38 | A hang can last 360 minutes | 25 minutes, and 40 for a release | Read the workflow files |
| 8 | C31 | 70 s before the first task, 0 tasks from the cache, 0 cache entries | Up to 64 to 70 s less, minus the time to load the cache, which nobody has measured | CI log and `gh cache list` |
| 9 | C24 | 162,535 bytes of library code, 6 WorkManager parts and 2 permissions in the release APK | None of these, and an APK about 80 to 100 KB smaller (estimate) | `apkanalyzer` on a release build |
| 10 | C28 | 92 `.proto` files, 225,915 bytes packed | 0 files | `unzip -v` |
| 11 | C27 | `resources.arsc` is 878,912 bytes | 504,024 bytes, tried on a copy of the APK: 374,888 bytes less | Size of the file in the APK |
| 12 | C25 | 5 start-up helpers and 4 tracing receivers | 3 helpers and no tracing receiver. At most 67 KB of code before packing goes; part of it stays for another library. | `apkanalyzer manifest print` |
| 13 | C18 | 2 downloads per preview. The Verge: 1,002,215 bytes for both. | 1 download of the whole page. The Verge: 969,446 bytes. | A test with a fake server that counts requests and bytes. Write it first. |

**Sizes together:** C27 and C28 add up to 600,803 bytes, 5.6% of the 10,716,472 bytes of the release APK. C29 comes on top, only for local builds.

<a id="c18-one-download-of-the-whole-page"></a>**C18: one download of the whole page.** Extend the class of the library and set its `htmlByteLimit` to 2,147,483,647. The title and the picture come from the first 32 KB today, where a site respects the limit; the site name and the media type come from the whole page. With the whole page for all four, a page whose tags come later loses nothing. The price is that C18 saves one of two downloads, and not most of the bytes:

| Page, bytes sent on 27 December | Today, both downloads | After, one download |
|---|---|---|
| The Verge | 969,446 + 32,769 | 969,446 |
| BBC | 658,403 + 658,403 | 658,403 |
| Wikipedia, "Mercury (planet)" | 1,327,694 + 1,327,325 | 1,327,685 |
| GitHub | 0 + 32,769 | 532,329 |

GitHub refuses the app's own request today, so its links get no site name and no media type. After C18 they get both, for a larger download. An earlier version of this list expected 32,769 bytes from The Verge: that was measured with the 32 KB limit, which C18 must not use.

<a id="c32-one-step-and-no-lost-test-task"></a>**C32: one step and no lost test task.** Remove the step "Run unit tests" and let the screenshot step run `./gradlew test :app:verifyRoborazziDebug --stacktrace`. `test` runs the unit tests of every module; today only `:app` has any. `:app:verifyRoborazziDebug` makes the same run of `:app` compare the screenshots. A dry run on this PC lists `:app:testDebugUnitTest` once, and still `:benchmark:test`. With `:app:verifyRoborazziDebug` alone, `:benchmark:test` is gone. The CI log must still show 326 passed tests and a screenshot check.

**CI together:** C32, C33 and C44 take an estimated 118 to 143 s off the usual 506 s. C44 counts once here, because after C32 the tests run only once.

**When a CI gain shows:**

| Shows on a branch at once | Shows only after a merge to master |
|---|---|
| C32, C33, C38, C44 and C46, and C34 on the pull request that brings it | C31. The action saves its cache only in runs on master. The first gain comes in the run after one good master run, and it lasts only while the cache is used at least every 7 days. |

C31 can also gain on branches with the setting `cache-read-only: false` in `android_build.yml`. The price is upload time on each branch run. For the release workflow, switch the cache off, so that a release never contains old build results. The 40 minutes of C38 are a guess: Manual Release has never run.

### After your yes

The times are for made-up bookmarks in SQLite on this PC, not in the app and not on a phone.

| Step | Idea | Before | After | How to measure |
|---|---|---|---|---|
| 14 | C15 | A scan of the table per bookmark. 200 of 5,000: 256 ms. 50 of 500: 1.4 ms. | A direct lookup: 2.5 ms and 0.7 ms | `EXPLAIN QUERY PLAN` (SCAN becomes SEARCH), and a timed test |
| 15 | C14 | 200 calls to delete 100 bookmarks, 100 to undo. 100 of 5,000: 169 ms. | 2 calls and 1 call, 4 ms | A test that counts calls. First write one that deletes several bookmarks and brings them back. |
| 16 | C06, C07, C04 | 2 server queries for the bookmarks. Conversion on the main thread. About 2,000 database calls for 1,000 bookmarks, 74 ms. | 1 query, a background thread, about 10 calls, 3 ms | Tests with a fake cloud: count queries and calls, and record the thread. First write tests for a bad row, a local change and a double link. |
| 17 | C20, after C18 | With a page that takes 5 s, the first write comes after about 5 s | About 0 s | A test with a fake preview and a simulated clock |
| 18 | C01 | First page of Recents with 5,000 bookmarks 2.3 ms, lookup by id 1.4 ms, both by scan | 0.13 ms and 0.005 ms, both by index | `EXPLAIN QUERY PLAN`, and the migration test for version 5 |

**Where my numbers differ from the separate agent's:** it measured 614 ms and 84 ms for C15, 220 ms and 5 ms for C14, and 58 to 177 ms and 4 to 5 ms for C04. The made-up bookmarks were not the same. The direction is the same each time. For the BBC front page it measured about 970,000 bytes per download, and I got 658,731 on 26 December and 658,403 on 27 December.

## 6. What must not be built twice?

`S` numbers are places in [slop-audit-2026-12-25.json](slop-audit-2026-12-25.json), bugs are in the [slop audit](slop-audit-2026-12-25.md).

| Idea | Same lines or same code as | What to do |
|---|---|---|
| **C24** | `S022`, `S026`, `S046`, `S094` | **The same change, line for line. Build it once, all four together.** |
| C06 | `S081` | The same lines. Build it once. |
| C32 | `S008` | The same edit: one Gradle call with `test` and `:app:verifyRoborazziDebug`, and the unit test step goes. Build it once. |
| C33 | `S007` | The same option. Build it once. |
| C31 | Bug 43 | The same fault. Build it once. |
| C18 | `S095`, `S096`, bug 35 | C18 and `S095` are the same change: one download of the whole page, without the 32 KB limit. Build it once. It mends bug 35. `S096` edits a function that stays. |
| C20 | `S105`, `S106`, bugs 9 and 13 | C20 replaces the code that `S105` merges. Mend bug 9 first: saving first would overwrite a stored bookmark even sooner. |
| C29 | Bug 36 | The same fault. Build it once. Then correct the warning in `AGENTS.md`, lines 127-128. |
| C34 | `S255`; `S013` to `S017` | Decide C34 before you tidy the steps of `pr_check.yml` |
| C44 | Bug 40; five trims in the test list; `S202` | The test list plans the same edits. Build it once, before the wait helpers are merged. |
| C46 | Test list: keep this test | It stays, and any miss still fails it |
| C04, C07 | Bugs 4, 6 and 7 | The same download. Decide them together. |
| C14 | Bug 14, `S120` | The same function. Mend the bug first. |
| C15 | Bug 1 | The same deletes. The cloud copy keeps them either way. |

No overlap was found for C01, C25, C27, C28 and C38.

Among the ideas that fell, these have a part in the slop audit that still counts: C03 (bug 5), C05 (bugs 1 and 2), C08 (bug 6), C17 (bug 21), C21 (bug 13), C35 (`S013`), C37 (`S247`) and C42 (`S031`). C45 waits for the unsteady test `AppStateStoreTest`, which the test list leaves open.

## 7. Limits

- **Not verified: any time on a phone.** That includes start-up, scrolling, sign-in and battery. Only a phone can show it.
- Not verified: that a release build still works after C24, C25, C27 and C28. Each needs a new release build and a run in the simulator.
- The sizes come from one release APK. A new build can differ a little.
- CI times vary by many seconds from run to run. Trust the counts in the logs more than one time.
