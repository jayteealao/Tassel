# Slop audit of the whole codebase, 2026-12-25

**About 4,030 lines can go, in 248 places in 119 files.** Nothing has been removed or fixed yet. 1,233 of those lines are one generated report and 483 are test data that no test reads. That leaves about 2,320 lines of code, settings, drawings and comments.

| | Places | Lines that can go |
|---|---|---|
| Can go now, low risk | 189 | 3,447 |
| Can go now, medium risk: test or look first | 22 | 357 |
| Waits for you: sign-in, cloud copy or deleting data | 37 | 230 |
| **Total** | **248** | **4,034** |

**The audit also found 43 real bugs. None of them was fixed at commit `e57ed66`.** The worst ones lose or change bookmarks, most of them only for people who sign in. Start with section 4.

- "Slop" is code that nobody needs. The kinds are defined in [slop-catalog-2026-12-25.md](slop-catalog-2026-12-25.md).
- Every place, with its exact lines, is in [slop-audit-2026-12-25.json](slop-audit-2026-12-25.json). Line numbers are those of commit `e57ed66`; no code or workflow has been committed since. Your own changes in two workflow files, not committed yet, move their later lines down by 5.
- **Read the `what` text of a place before you touch it.** Many places are changes and not plain removals. The text says what comes in their place and what must stay.
- Whole test functions are not counted here. They are in [test-verdicts-2026-12-25.md](test-verdicts-2026-12-25.md).

## 1. What kinds of slop are there?

| Kind | What it means | Places | Lines |
|---|---|---|---|
| `SLOP-FILES` | A file that nothing reads | 5 | 1,757 |
| `SLOP-DEAD` | Code or settings that nothing uses | 109 | 1,391 |
| `SLOP-DUP` | The same thing written several times | 101 | 695 |
| `SLOP-WRAP` | A wrapper that adds nothing | 9 | 66 |
| `SLOP-COMMENT` | A comment that repeats the code | 7 | 54 |
| `SLOP-GATE` | A check that cannot stop anything | 1 | 31 |
| `SLOP-OPTION` | An option that nobody sets | 7 | 19 |
| `SLOP-ABSTRACT` | Structure that nobody needs yet | 2 | 10 |
| `SLOP-LEGACY` | Support for something old that is gone | 2 | 4 |
| `SLOP-HISTORY` | A comment that tells an old story | 1 | 4 |
| `SLOP-IMPOSSIBLE` | Handling for a case that cannot happen | 1 | 3 |
| `SLOP-SWALLOW` | An error that disappears | 3 | 0 |

By area: app code 1,071 lines, tests 822, build files 409, drawings and other resources 393, CI 106, and the generated report 1,233.

Ten places count 0 lines, because they need a change and not a removal, or because the change adds as much as it takes away. Three of those are errors that disappear without a trace.

## 2. What can go, and how risky is it?

| Group | Places | Lines | Risk |
|---|---|---|---|
| A. Files that nothing uses | 18 | 2,171 | Low |
| B. Build files, style rules, manifest | 30 | 377 | Low |
| C. CI steps | 13 | 106 | Low |
| D. WorkManager | 4 | 115 | Medium |
| E. Two collections that cannot be opened | 4 | 70 | Medium |
| F. Dead code in the app | 41 | 264 | Low; S169 is medium |
| G. Duplicates and wrappers in the app | 36 | 277 | Low; S115, S136, S137 and S144 are medium |
| H. Link preview, saved "last folder" | 2 | 59 | Medium |
| I. Settings of the release build | 2 | 43 | Medium |
| J. Shared test code | 56 | 279 | Low |
| K. Wait helpers and similar in tests | 5 | 43 | Medium |
| L. Waits for you | 37 | 230 | See below |

**Where you could notice a change in the app:**

- **S169, the folder sheet.** One of its lines is the "Try again" button after a failed move. If the line is only removed, the button disappears, and no test looks for it. The line must call the move again instead. Write a test for the button first.
- **S144, the Back button.** The round mark while you press grows from 40 to 48 dp, as on the other bar buttons. No test looks at it.
- **S115, S136 and S137, the section headings.** They look the same. TalkBack, the screen reader, marks a larger area around them. No test looks at that area.
- **S095 and S106, the link preview.** S095 downloads each page once and reads all of it. With the 32 KB limit of the library, a page whose tags come later would lose its site name and its media type, which the Videos collection filters on. S106 also mends bug 19.

**Some places must go together or in a fixed order**, or the build breaks. The `what` text of each place in the JSON names the others and the lines to edit with it. The largest sets:

| Go together | Places |
|---|---|
| Functions without a caller, from the view model down to the database and the test fake | First delete the test `bookmark count follows added bookmarks`, as the test list says. Then S059, S062, S063, S069, S102, S180, S261, S262, S263 |
| The unused upload of all bookmarks (waits) | S060, S064, S065, S070, S077, S080, part of S181 |
| WorkManager | S022, S026, S046, S094 |
| Setting the signed-in user (waits) | First mend `test that repository makes call to isUserSet`, as the test list says. No test guards the shared helper, because three constructors make the same call, so whoever builds it writes one first. Then S067 and S068 as one change |
| The two hidden collections | S061, S066, S092, S182 |
| The retry of the folder sheet | S170 first or with them; S168 and S169 as one change; S171 after S170 |
| The form that adds a bookmark (waits) | S104, S111 and S112 as one change; S105, then S106 |
| The placeholder drawing: `BookmarkCard.kt:242` still loads it | S157 first, then S158 |

**A. Files that nothing uses.** The largest is `app/tmp/full-r8-config.txt` (1,233 lines), a report of an old build. Next is `bookmarkfoldercsvjson.json` (397 lines) in the test resources, a test data file that no test reads. The rest is `bookmarkcsvjson.json`, seven drawings, two SVG files, two theme files and four Kotlin files. One drawing, `placeholder.xml` (S158), can only go with or after S157 of group F.

**B. Build files, style rules, manifest.** 302 lines are in `config/detekt/detekt.yml`: 89 rules that are switched off, 13 rules that can never run here, a check that ktlint has too, and old comments. The rest is unused libraries, repeated default settings, an old setting for resource names (S031), and a Wi-Fi permission that nothing uses.

**C. CI steps.** The largest are the signing steps in two workflows that only make debug builds. In Android Build, the unit test step repeats the work of the screenshot step after it. The two become one Gradle call, `./gradlew test :app:verifyRoborazziDebug --stacktrace`, so the tests of every module still run. This is C32 of the [cost list](cost-perf-ideas-2026-12-25.md).

**D. WorkManager.** The app includes this library, but its only worker is commented out. The four parts only work as one change: `utils/worker.kt`, `app/build.gradle`, `gradle/libs.versions.toml` and the start-up entry in the manifest.

**E. Two collections that cannot be opened.** "Most visited" and "Recently viewed" are built, but no screen links to them. Do you still want them? If so, keep this group.

**F. Dead code in the app.** Mostly in `StorageServiceImpl.kt` (71 lines, 65 of them commented-out sample code), then functions without a caller in the two repositories, the DAOs and the view models.

**G. Duplicates and wrappers.** The thin line between rows is written out by hand 14 times (57 lines, without the copy in the search header). The search header exists twice (34). The folder sheet has two versions (27). The small icon button is written out four times; one of the four is the Delete button and waits.

**H. Two changes to test first.**
- `OpenGraphunfurlExtension.kt` copies the page download of the library it uses (50 lines). This is C18 of the cost list. No test covers this, so write one first. The Add form has its own copy of the preview fetch; that part is in the save and waits (group L).
- A saved "last folder" setting is never read (9 lines). Three tests use it and must move to another setting.

**I. Settings of the release build.** 40 lines of `proguard-rules.pro` repeat rules that a library brings itself. The `profileable` entry in the manifest is on in release builds although the build file switches it off. Test a real release build after this change.

**J and K. Shared test code.** 28 test files each set the same Android version (82 lines); one line in `robolectric.properties` can do it. The other places are copied helpers. Two more test files repeat it, but the test list removes all their tests.

**L. Waits for you.** These lines look as unneeded as the rest. One rule decides which places wait. **A place waits when its edit touches code that signs in or out, reads or writes the cloud copy, changes a table or a database update, or starts, carries out or undoes a deletion of your data.** I applied it to each place like this:

- **Functions:** a line waits when it is in a function that does one of these things, or that directly calls the function that does it. So the save of the Add form waits, because it calls the upload.
- **Screens:** in the code that draws a screen, only the button, row or message that starts or undoes a deletion waits, and the row in Settings for signing in and out. The rest of that screen does not.
- **What belongs to it:** a place also waits when it is one change with such a place, or exists only for one.
- **What does not wait:** comments of every kind and commented-out code, also inside such a function (S078, S120). They never run, so nothing changes when they go. A screen around a move of bookmarks or folders does not wait either (S119, S125, S175, S176): a move deletes nothing, and the code that uploads it is not touched.

No place changes the database tables.

| Place | Lines |
|---|---|
| An upload of all bookmarks that nothing calls: `BookmarkRepository.kt`, `StorageServiceImpl.kt`, `StorageService.kt`, `BookmarkDao.kt`, `BookmarkViewModel.kt` and an interface | 55 |
| A live reader of the cloud copy that nothing starts, `StorageServiceImpl.kt:55-83`, `StorageService.kt:9-15` | 41 |
| The bookmark row, written four times: Recents, Search, a folder and a collection. Each holds the swipe that deletes | 38 |
| The "Deleted" message with Undo, written twice, `SmartCollectionScreen.kt:90-106` | 10 |
| Three needless wrappers around the call that deletes a bookmark: Recents, Search, collections | 10 |
| A folder upload that nothing calls, `FolderRepository.kt:94-98` | 6 |
| Setting the signed-in user, written out in both repositories | 3 |
| A count query at each sign-in whose answer is only logged, `StorageServiceImpl.kt:108-111` | 6 |
| `deleteFolder(folder)`, never called | 3 |
| Test versions of these functions, `FakeRepository.kt` | 9 |
| An account label that is never shown, in Settings | 1 |
| The parent folder stored twice for an undo | 2 |
| The save of the Add form: its own copy of the preview fetch and a "saved" mark that no screen reads, `NewBookmarkViewModel.kt`, `AddBookmarkUiState.kt` | 25 |
| The Delete button of the selection bar and its three neighbours, `SelectionTopBar.kt:85-101` | 16 |
| A function that only renames an event, called in the delete of a selection, `FolderViewModel.kt:256-260` | 5 |
| Uploads that fail without a trace, `StorageServiceImpl.kt:145-157`, the step after sign-in, `TasselNavDisplay.kt:166`, and a share card that hides a failed Undo or upload, `ShareViewModel.kt:288-299` | 0 |

Decide on bugs 1 and 2 before you remove the unused upload: their repair may need it.

## 3. What looks like slop but stays?

A second agent tried to prove that each finding is needed. This is where the second agents looked, with an example of what they found needed there:

| Where they looked | Example of what must stay |
|---|---|
| Settings and the manifest | `network_security_config.xml` keeps plain `http` links working, so only the repeated setting in the manifest can go |
| Entry points: launcher, share window, routes, workers | The launcher icons use the colour in `values/ic_launcher_background.xml`, so only the drawing with the same name can go |
| Build scripts and CI | `app/build.gradle:69` names a test runner that the library on line 255 brings in |
| Code that is loaded by name: Hilt, JSON, R8 rules, drawings | Firestore writes bookmarks and folders by reflection, so the R8 rule for the model classes stays |
| Saved data and the cloud copy | The database columns `openCount` and `last_opened` stay, also if the two hidden collections go |

Not every proof names all of these places. A word search finds at least one of them in 142 of the 283 proofs.

They judged these places needed:

| Place | Why it stays |
|---|---|
| Style checks that cannot fail the build, `android_build.yml:66-68` | Without this setting, each push fails on the old list of style faults |
| Setup steps repeated in the workflows, `manual-release.yml:28-35` | Sharing them saves about nothing |
| Compose report switch, `app/build.gradle:149-154` | One of your saved run configurations uses it |
| Two device-test libraries, `app/build.gradle:254-255` | The device tests use them |
| Third copy of "set the signed-in user", `BookmarkViewModel.kt:192-194, 248-252` | It repairs a sign-in that was broken off half-way |
| Name field of the folder sheet, `FolderBottomSheet.kt:372-460` | It differs from the other field in colour and in what a screen reader says |
| `tassel_app_icon.xml` | `PRODUCT.md` says that it stays |
| Two style rules, `detekt.yml:500-505, 611-614` | They find things that ktlint does not |

It could not settle these, so they stay until you decide:

| Place | The question |
|---|---|
| `pr_check.yml`, the whole workflow | It builds the app a second time, but only it posts the result on the pull request. Do you still want that comment? **Your answer:** stop it on pull requests. It now runs only when someone starts it by hand. |
| `toggleFavoriteStatus`, `BookmarkViewModel.kt:268-270` | Will there be a star button? See bug 23. |
| Upload of all folders, `FolderRepository.kt:47-54`, `StorageServiceImpl.kt:134-144` | The repair of bug 2 may need it. **Your answer:** keep it, and repair cloud sync with it. |
| Largest width of the bar buttons, `ToggleViewButton.kt:93, 269-270` | It was planned but has no effect. Repair or remove? |
| Info style of the notice, `Notice.kt:30` | The approved design has an "Offline" notice that is not built |

## 4. Which real bugs were found?

The agents reported 161 bugs. Many were the same bug seen from several files. The 43 below are left; the reports that I dropped are at the end of this section. Bugs 42 and 43 were added later, so they stand out of order. **Shown** means that the code itself shows the fault. **Likely** means that the code points to it, but only a run can prove it. No bug was reproduced in the running app.

### Bugs that lose or change saved data

**Only for people who sign in:**

1. **Deleted bookmarks and folders come back.** Shown. `BookmarkRepository.kt:61-65`, `FolderRepository.kt:99-102`. Delete a bookmark, sign out, sign in: it is back. The app never deletes anything in the cloud. If you undo the delete of a folder, the restored folder gets a new number, so the next sign-in can add the old one beside it.
2. **Signing in uploads nothing.** Shown. `AccountViewModel.kt:71`. Save links while signed out, then sign in. The links stay on this phone only, although `ShareViewModel.kt:159-160` counts on a "next sync". Moving any bookmark later does upload the bookmarks, but not the older folders.
3. **Two phones overwrite each other's folders.** Shown. `Folder.kt:23`, `StorageServiceImpl.kt:155`. Each phone numbers its folders 1, 2, 3, and that number is also the name in the cloud. Make "Work" on one phone and "Recipes" on another: the later one replaces the first, and bookmarks end up in the wrong folder.
4. **Signing in resets what you have read.** Shown. `StorageServiceImpl.kt:248-260`, `BookmarkRepository.kt:143`. For each uploaded bookmark, the read mark, the favorite mark, the open count and the last opened time go back to empty.
5. **A slow upload undoes a newer change.** Shown. `BookmarkRepository.kt:97-102`. Save a link on a slow connection and delete or edit it before the upload ends. The app then writes the old copy back.
6. **An edit made while signed out is lost at the next sign-in.** Shown. `NewBookmarkViewModel.kt:286-293`, `BookmarkRepository.kt:142-143`. The edited bookmark still counts as uploaded, so the old cloud copy replaces it. The same happens to an edit made without a connection, if the app is closed before the connection returns. If the link itself was edited, the old link comes back as a second bookmark with the same id. Recents may then crash (likely), because its list needs a different id for each row.
7. **If reading the folders fails, no bookmarks arrive, and sign-in still says it is done.** Shown. `StorageServiceImpl.kt:123-132`, `AccountViewModel.kt:71-72`. Nothing handles the failure.
8. **A folder made or moved offline may never reach the cloud.** Likely. `NetworkModule.kt:25`, `StorageServiceImpl.kt:153-157`. If the app is closed before the connection returns, the upload is gone, and nothing marks the folder as not uploaded.

**For everybody:**

9. **Adding a link that you already have overwrites it.** Shown. `NewBookmarkViewModel.kt:295-319`. Add a saved link again in the Add form. Its folder, date, read mark and title are replaced without a question. Editing does check for this (line 281), and so does sharing.
10. **Select all in Search selects every bookmark.** Shown. `BookmarkViewModel.kt:198-199`, `RecentsScreen.kt:104-113`. Search, select one result, tap Select all, then Delete: everything is deleted, not only the results. Undo is offered for a short time.
11. **On a wide window, Select all in the folder list also takes bookmarks that the list does not show.** Shown. `FolderViewModel.kt:268-282`, `FolderScreen.kt:431-432`.
12. **A shared link that ends in ")" is saved wrong.** Shown. `SharedLink.kt:10, 24`. Share a Wikipedia address such as `…/Mercury_(planet)`: the last bracket is cut off, and the saved link opens the wrong page.
13. **The title of one page sticks to the next link.** Shown. `NewBookmarkViewModel.kt:239-242`. In the Add form, enter a link, wait for its title, then replace the link. The first title stays and is saved.
14. **A failed folder delete can leave things half moved, but says "Nothing was changed".** Likely. `FolderViewModel.kt:296-318, 465`. The delete is three separate writes. A move of folders and bookmarks together has the same weakness, `FolderMoves.kt:41-44`.
15. **Undo can crash when the folder is gone.** Likely. `BookmarkViewModel.kt:220-224`. Delete a bookmark in Recents, delete its folder, then tap Undo.

### The settings race

16. **A setting changed right after start-up can be lost.** Shown in the code, never seen in a run. `AppStateSync.kt:35-39`. The app reads the settings file at start, and the settings library then reads it a second time. If you change the theme between those two moments, the second read puts the old value back.
17. **After one failed read or write, settings are no longer saved.** Likely. `AppStateSync.kt:37-46, 54-66`. After a failed write, a restart of the app helps. After a damaged settings file, it does not: nothing repairs or deletes the file, so each start fails again until the app's data is cleared.

`AppStateStoreTest.stored_settings_come_back_and_unkept_state_does_not` failed in 3 of 10 baseline runs. It was seen as a sign of bug 16.

- **Settled:** bug 16 is real in the code, and this test cannot show it. The test starts without a file, so there is no old value to put back.
- **Likely:** the test disturbs itself. It opens the file every 20 ms, and Windows does not let the library replace a file that is open. The failed write then stops the saving (bug 17), and the test waits until its time is up.
- **Not settled:** nobody caught that failed write in a failing run. To settle it, print the app's log when the test fails. To prove bug 16, write a test that starts with a stored value and holds back the second read.

### Faults that you can see

| # | What happens | Where | Certainty |
|---|---|---|---|
| 18 | A refused save shows "couldn't write to this phone's storage", also when the real reason is that the link is already saved | `AddNewBookmarkScreen.kt:168-171` | Shown |
| 19 | For a page without an icon or a picture, the text "null" is saved as its address. For the icon, the row then tries to load "null". | `NewBookmarkViewModel.kt:424-425` | Shown |
| 20 | Some valid links are refused, for example with a `\|` or an accented letter in the host | `LinkCheck.kt:30-33` | Likely |
| 21 | After a move to a folder made during the search, the result still says "Home" | `BookmarkViewModel.kt:91-97` | Shown |
| 22 | The "went to Home" message after an undo appears again each time the screen returns | `FolderMoveController.kt:131`, `RecentsScreen.kt:180-184`, `FolderScreen.kt:232-235` | Shown |
| 23 | Favorites is always empty, because no button stars a bookmark | `BookmarkViewModel.kt:268`, `SmartCollection.kt:71` | Shown |
| 24 | When Undo of a move fails, nothing tells you | `FolderMoveController.kt:134-136` | Shown |
| 25 | Opening a link crashes when no app can open it | `RecentsScreen.kt:317` and three more screens | Likely |
| 26 | The number on the "This week" chip in Recents keeps the seven-day limit from the moment Recents was made. After three days in memory it counts ten days, so it can be higher than the list that the chip opens. The list is right: it takes a new limit each time you open it, and keeps that one while it is open. | `BookmarkRepository.kt:205`, `BookmarkViewModel.kt:256-257` | Shown |
| 27 | Search marks each word, but only finds the words together and in that order | `SearchText.kt:23-30`, `BookmarkRepository.kt:39` | Shown |
| 28 | In the share window, the folder sheet disappears at once and does not slide away | `ShareSheet.kt:85` | Shown |
| 29 | After you confirm a folder, or make one in a sheet that was opened only for that, the sheet slides away with its content already empty. Closing with the X is fine. | `FolderBottomSheet.kt:101-114`, `FolderSheetController.kt:182-183, 211-214` | Shown |
| 30 | Cancel while a folder is being made: the folder is made anyway and the whole sheet closes | `FolderSheetController.kt:138-145, 181-183` | Shown |
| 31 | The sheet says "Move the bookmarks" when only folders are moved | `FolderSheetModel.kt:204` | Shown |
| 32 | On a wide window, Home without bookmarks says "Nothing filed yet" beside a list of folders | `FolderScreen.kt:450-457` | Shown |
| 33 | A bookmark without a title shows the last part of its address twice when the app cannot read the host: `https://my_site.example.com/a` becomes `https://my_site.example.com/a/a` | `BookmarkCard.kt:206-223` | Shown |
| 34 | Moving bookmarks out of a collection offers no Undo; this may be a choice | `SmartCollectionViewModel.kt:68-70` | Shown |
| 35 | Each link preview downloads the page twice, and asks for the first part in a form that is not valid, so a server may send the whole page | `OpenGraphunfurlExtension.kt:17-20, 54` | Shown |
| 42 | When search opens with the last query still in it, the cursor stands before the text. Type "x" and "rust" becomes "xrust". The reference screenshot `search_light.png` shows it. | `TopAppBar.kt:293-295` | Shown |

### Release, CI and tests

| # | What happens | Where | Certainty |
|---|---|---|---|
| 36 | **A local file is packed into local builds, although no code uses it.** Git ignores the file, so a build in CI does not have it. | `app/src/main/assets`, `.gitignore:20` | Shown |
| 37 | Manual Release always stops, because a secret that it needs does not exist. The signing secrets have other names too. So once the first stop is mended, the workflow can draft a release without an APK and still end green. | `manual-release.yml:50, 76-79, 100` | Shown |
| 38 | Each release has version code 1 and name 1.0, whatever version you type in. Android cannot tell two releases apart. | `app/build.gradle:66-67`, `manual-release.yml:92` | Shown |
| 39 | A manual PR check builds the chosen branch, not the pull request, but posts the result on the pull request | `pr_check.yml:24-25, 100` | Shown |
| 40 | Four tests always wait their full five seconds, because they compare a set with a list | `FolderViewModelTest.kt:344`, `FolderMoveUndoTest.kt:183` | Shown |
| 41 | The style check skips three Kotlin files | `buildscripts/detekt.gradle:11` | Shown |
| 43 | The Gradle cache does not work in CI. Loading it fails with error 400, saving fails too, and the repo has no saved cache. So each run downloads everything again. | `android_build.yml:22`, `pr_check.yml:34`, `manual-release.yml:35` | Shown |

### Reports that I dropped

**Same cause as a bug above:**
- A slow preview of an old link replaces the newer one, `NewBookmarkViewModel.kt:219`: mend it with bug 13.

**Only a run can show it:**
- The bottom bar marks Recents for a moment while it slides away, `TasselApp.kt:101-105`.
- Fast typing in Search may lose a letter, `TopAppBar.kt:294-295`.
- With a real keyboard, the focus may land in the hidden search field of Recents, `TopAppBar.kt:261`.
- If Firebase itself ends the session, the sign-in screen may close at once, `AccountViewModel.kt:72`.
- On a phone below Android 14, the scroll benchmark may run on an empty list, `RecentsScrollBenchmark.kt:28`.
- The last flings of that benchmark may hit the end of the list, `RecentsScrollBenchmark.kt:47`.

**Very small:**
- The sign-in screen opens with the message of the last failed try, `LoginScreen.kt:55-56`.
- Back in Search, the keyboard may open again, `SearchContent.kt:74`.
- The "name exists" message goes away when the phone turns, `FolderBottomSheet.kt:382`.
- A preview that failed is not tried again for the same link, `NewBookmarkViewModel.kt:229`.
- An email address counts as a web link, `LinkCheck.kt:29`.
- "Try again" after a failed search shows no sign of work, `BookmarkViewModel.kt:365-368`.
- A pull request from a fork would fail at its comment step, `pr_check.yml:167`; there has been none.

**About the tests, not the app:**
- The screenshot check allows 2,586 changed pixels in `search_light.png`, and its back arrow has 542, so a missing icon can pass, `ScreenshotTolerance.kt:33`. For group G, look at the icons yourself.

## 5. How was this done, and what are the limits?

- **Reading:** 27 agents read 206 files in full, 24,734 lines. Section 6 says which agent read which file.
- **Searching:** 4 more agents searched across the files: for duplicates, dead code, build and CI, and cost and speed.
- **Checking:** a second agent gave its own verdict on each of the 283 findings, with its proof.
- **283 findings:** 267 were judged not needed, 9 needed and 7 unsure. Many described the same lines, so I merged them.
- **Counting:** each line counts once. For a duplicate, one copy stays, and the count is what is left after the merge. For merges the number is therefore an estimate. It is a little high, because the lines of a new shared function are not taken off everywhere.
- **Overlap with the test list:** seven findings are not counted here, because the test list already covers those lines. Two of them were counted in earlier versions, as S240 and S241: three lines of FolderViewModelTest.
- **Checked:** a script found the quoted text of every place inside its own lines at commit `e57ed66`. A separate checker opened every medium-risk place, every place that waited at that time, more than 40 others and all 41 bugs of the first version. A second checker found that some short texts had lost a condition or the right reason of the full finding. A third checker found that bug 26 described the wrong fault.
- **Compared again:** I then compared all 263 entries of the list, one by one, with their full findings and with the code. The text, lines, risk or waiting mark of 138 changed, and one place was added (S264). After the third check I compared all 43 bugs with their full reports: bug 26 was corrected, and the text or place of seven others was completed (1, 6, 19, 22, 35, 36 and 37).
- **Order:** the sets in section 2 come from a search for each removed name in the rest of the code, not from a build.
- **Main limit:** the findings come from reading. Nothing was removed, built or run to test them. Each group still needs a build, the full test suite and the screenshot check after its removal.

## 6. Which agent read which file?

Each row is one agent. "…" stands for the package folder; Kotlin files are named without `.kt`.

| Agent | Files | Number | Lines |
|---|---|---|---|
| 0 | `app/src/main/java/…`: IntentActivity, MainActivity, MainApplication; `app/src/main/java/…/data`: AppDatabase, BookmarkDao, FolderDao; `app/src/main/java/…/data/appstate`: AppStateKeys, AppStateSync, NavigationSettings, NightModeApplier, ThemeSettings; `app/src/main/java/…/data/repository`: BookmarkRepository, FolderMoves, FolderRepository, IBookmarkRepository | 15 | 1,146 |
| 1 | `app/src/main/java/…/data/repository`: IFolderRepository; `app/src/main/java/…/di`: AppStateModule, CoroutineModule, DatabaseModule, NetworkModule, PreviewModule, RepositoryModule, ServiceModule; `app/src/main/java/…/model`: Bookmark, BookmarkUiState, DeletedFolderWithBookmarks, Folder, FolderSummary, MovedFolderState, SmartCollection; `app/src/main/java/…/navigation`: FolderPanes, FolderStack, TasselApp, TasselNavDisplay, TasselRoute | 20 | 1,129 |
| 2 | `app/src/main/java/…/navigation`: TopLevelNav; `app/src/main/java/…/screens`: AccountViewModel; `app/src/main/java/…/screens/collections`: SmartCollectionScreen, SmartCollectionViewModel; `app/src/main/java/…/screens/create`: AddBookmarkComponents, AddBookmarkUiState | 6 | 955 |
| 3 | `app/src/main/java/…/screens/create`: AddNewBookmarkScreen, BookmarkFormState, LinkCheck, NewBookmarkViewModel | 4 | 745 |
| 4 | `app/src/main/java/…/screens/folders`: FolderScreen, FolderViewModel | 2 | 1,018 |
| 5 | `app/src/main/java/…/screens/login`: LoginScreen, LoginUiState; `app/src/main/java/…/screens/recents`: BookmarkViewModel, RecentsScreen | 4 | 987 |
| 6 | `app/src/main/java/…/screens/recents`: SearchContent; `app/src/main/java/…/screens/settings`: SettingsScreen, SettingsViewModel; `app/src/main/java/…/screens/share`: LinkPreviewer, ShareSheet, ShareUiState | 6 | 969 |
| 7 | `app/src/main/java/…/screens/share`: ShareViewModel, SharedLink; `app/src/main/java/…/service`: AccountService, AccountServiceImpl, GoogleIdTokenSource, StorageService, StorageServiceImpl; `app/src/main/java/…/ui`: BookmarkCard, BookmarkShape | 9 | 1,109 |
| 8 | `app/src/main/java/…/ui`: EmptyFolder, FolderBottomSheet, FolderCard, FolderDropDownMenu, NavDrawer, SelectionCheckbox, SelectionTopBar | 7 | 1,105 |
| 9 | `app/src/main/java/…/ui`: SmartCollectionCard, SmartCollectionsSection, SwipeBox, ToggleViewButton, TopAppBar; `app/src/main/java/…/ui/components`: Breadcrumb, ListItem | 7 | 1,117 |
| 10 | `app/src/main/java/…/ui/components`: Notice, Segmented, SkeletonRow, StatusIcons, TasselButton, TasselSnackbar; `app/src/main/java/…/ui/foldersheet`: FolderMoveController, FolderSheetController | 8 | 981 |
| 11 | `app/src/main/java/…/ui/foldersheet`: FolderSheetModel; `app/src/main/java/…/ui/search`: SearchText; `app/src/main/java/…/ui/state`: SavedStateContainers; `app/src/main/java/…/ui/theme`: ColorSchemes, DesignTokens, ElevationTokens, NightMode, Shape, SystemBars, TasselColors, Theme, Type; `app/src/main/java/…/utils`: OpenGraphunfurlExtension, worker | 14 | 1,067 |
| 12 | `benchmark/src/main/java/…/benchmark`: RecentsScrollBenchmark, StartupBenchmark; `benchmark/src/profileGen/java/…/benchmark`: BaselineProfileGenerator | 3 | 184 |
| 13 | `app/src/androidTest/java/…`: DatabaseTests, ExampleInstrumentedTest; `app/src/test/java/…`: AccountViewModelTest, AppStateStoreTest, BookmarkFormScreenTest, BookmarkFormScreenshotTest, BookmarkRowTextTest, BookmarkThumbnailTest, BookmarkViewModelTest | 9 | 998 |
| 14 | `app/src/test/java/…`: CloudBookmarkMappingTest, ColorGateTest, ContrastTest, DataLayerContractTest, DatabaseTests, DeleteUndoOnceTest, ElevationOverlayTest, FakeAccountService, FakeRepository | 9 | 974 |
| 15 | `app/src/test/java/…`: FolderBottomSheetTest, FolderMoveUndoTest, FolderPanesTest, FolderScreenTest, FolderScreenshotTest | 5 | 981 |
| 16 | `app/src/test/java/…`: FolderSheetControllerTest, FolderSheetScreenshotTest, FolderStackTest, FolderViewModelTest, GoogleIdTokenSourceTest, LinkCheckTest | 6 | 928 |
| 17 | `app/src/test/java/…`: LoginScreenTest, LoginScreenshotTest, MigrationTest, NavChromeTest, NavigationTest, NewBookmarkFormRaceTest | 6 | 858 |
| 18 | `app/src/test/java/…`: NewBookmarkViewmodelUnitTest, RecentsScreenTest, RecentsScreenshotTest | 3 | 886 |
| 19 | `app/src/test/java/…`: ScreenStateRestoreTest, ScreenshotTolerance, SearchScreenTest, SearchScreenshotTest, SearchTextTest | 5 | 758 |
| 20 | `app/src/test/java/…`: SearchViewModelTest, SelectionScopeTest, SettingsScreenshotTest, ShareFolderMoveSyncTest, ShareSheetScreenshotTest | 5 | 696 |
| 21 | `app/src/test/java/…`: ShareSheetTest, ShareViewModelTest, ShareWindowThemeTest, SharedLinkTest, SmartCollectionScreenTest | 5 | 997 |
| 22 | `app/src/test/java/…`: SmartCollectionScreenshotTest, SnapshotNotificationsOnTestThread, SwipeBoxTest, TasselTestApplication, ThemeChoiceTest, ThemeSchemeTest, TransformRestoreTest, UiStateContractTest | 8 | 910 |
| 23 | `app/src/test/java/…`: WideWindowScreenshotTest, WideWindowTest | 2 | 476 |
| 24 | `.github/workflows`: android_build.yml, manual-release.yml, pr_check.yml; `app`: build.gradle, proguard-rules.pro; `app/src/main`: AndroidManifest.xml; `app/src/main/res/drawable`: folder_arrow_left_outline.xml, folder_plus_outline.xml, folder_remove_outline.xml, ic_emptyfolder.xml, ic_launcher_background.xml, ic_launcher_foreground.xml, icoutlinedelete.xml, placeholder.xml, tassel_app_icon.xml; `app/src/main/res/mipmap-anydpi-v26`: ic_launcher.xml, ic_launcher_round.xml; `app/src/main/res/values-night`: colors.xml, themes.xml; `app/src/main/res/values`: colors.xml, ic_launcher_background.xml, strings.xml, styles.xml, themes.xml; `app/src/main/res/xml`: network_security_config.xml; `app/src/test/resources`: bookmarkcsvjson.json | 26 | 1,350 |
| 25 | `app/src/test/resources`: bookmarkfoldercsvjson.json, robolectric.properties; `benchmark`: build.gradle; `benchmark/src/main`: AndroidManifest.xml; `(root)`: build.gradle, gradle.properties; `buildscripts`: dependency-gate.gradle, detekt.gradle, ktlint.gradle; `config/detekt`: detekt.yml; `gradle`: libs.versions.toml | 11 | 1,392 |
| 26 | `(root)`: settings.gradle | 1 | 18 |
| **All** | | **206** | **24,734** |

At commit `e57ed66`, git holds 423 files. No agent of this table had the other 217:

| Files | Number | What was done |
|---|---|---|
| `.editorconfig`, `.gitignore`, `app/.gitignore`, `gradle-wrapper.properties`, the Robolectric service file in `META-INF/services` | 5 | I read them |
| `Tassel_App_Icon.svg`, `emptyfolder.svg`, `app/tmp/full-r8-config.txt` | 3 | Already in group A |
| Generated: four database schemas, `baseline-prof.txt`, `gradlew`, `gradlew.bat`; and `google-services.json` (names of its fields only) | 8 | I checked who uses them, not each line |
| 47 reference screenshots, 10 launcher icons, one store icon, `gradle-wrapper.jar` | 59 | I checked who uses the pictures |
| Documents: `.ai/design` (59), `docs` (6), `AGENTS.md`, `CLAUDE.md`, `DESIGN.md`, `PRODUCT.md`, `README.md` | 70 | Left out: not code |
| Your own tool settings: `.claude` (54), `.idea` (18) | 72 | Left out: private or with changes that you have not committed |

These files gave one new thing: eight lines of `.gitignore` (4 to 10, and 19) repeat a broader line (17, 26 and 27). They are not counted above, because you have uncommitted changes in that file. The rest stays:
- The four schemas are needed for the database updates and their tests.
- A test uses each of the 47 screenshots.
- No code reads the store icon `ic_launcher-playstore.png`, but `PRODUCT.md` says that the launcher icon stays.
