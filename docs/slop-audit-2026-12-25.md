# Slop audit of the whole codebase, 2026-12-25

**About 4,050 lines can go, in 246 places in 119 files.** Nothing has been removed or fixed yet. 1,233 of those lines are one generated report and 483 are test data that no test reads. That leaves about 2,340 lines of code, settings, drawings and comments.

| | Places | Lines that can go |
|---|---|---|
| Can go now, low risk | 208 | 3,591 |
| Can go now, medium risk: test first | 21 | 380 |
| Waits for you: sign-in, cloud copy or deleting data | 17 | 83 |
| **Total** | **246** | **4,054** |

**The audit also found 41 real bugs. None of them is fixed.** The worst ones lose or change bookmarks, most of them only for people who sign in. Start with section 4.

- "Slop" is code that nobody needs. The kinds are defined in [slop-catalog-2026-12-25.md](slop-catalog-2026-12-25.md).
- Every place, with its exact lines, is in [slop-audit-2026-12-25.json](slop-audit-2026-12-25.json). Line numbers are those of commit `e57ed66`.
- Whole test functions are not counted here. They are in [test-verdicts-2026-12-25.md](test-verdicts-2026-12-25.md).

## 1. What kinds of slop are there?

| Kind | What it means | Places | Lines |
|---|---|---|---|
| `SLOP-FILES` | A file that nothing reads | 5 | 1,757 |
| `SLOP-DEAD` | Code or settings that nothing uses | 107 | 1,403 |
| `SLOP-DUP` | The same thing written several times | 100 | 699 |
| `SLOP-WRAP` | A wrapper that adds nothing | 8 | 63 |
| `SLOP-COMMENT` | A comment that repeats the code | 7 | 54 |
| `SLOP-GATE` | A check that cannot stop anything | 1 | 31 |
| `SLOP-OPTION` | An option that nobody sets | 7 | 23 |
| `SLOP-ABSTRACT` | Structure that nobody needs yet | 2 | 10 |
| `SLOP-LEGACY` | Support for something old that is gone | 2 | 4 |
| `SLOP-HISTORY` | A comment that tells an old story | 1 | 4 |
| `SLOP-NOFAIL` | A check that cannot fail | 2 | 3 |
| `SLOP-IMPOSSIBLE` | Handling for a case that cannot happen | 1 | 3 |
| `SLOP-SWALLOW` | An error that disappears | 3 | 0 |

By area: app code 1,090 lines, tests 825, build files 407, drawings and other resources 393, CI 106, and the generated report 1,233.

Seven places count 0 lines, because they need a change and not a removal. Three of those are errors that disappear without a trace.

## 2. What can go, and how risky is it?

| Group | Places | Lines | Risk |
|---|---|---|---|
| A. Files that nothing uses | 18 | 2,171 | Low |
| B. Build files, style rules, manifest | 29 | 375 | Low |
| C. CI steps | 13 | 106 | Low |
| D. WorkManager | 4 | 115 | Medium |
| E. Two collections that cannot be opened | 4 | 70 | Medium |
| F. Dead code in the app | 47 | 327 | Low |
| G. Duplicates and wrappers in the app | 42 | 319 | Low |
| H. Bookmark row, link preview, saved "last folder" | 7 | 117 | Medium |
| I. Settings of the release build | 2 | 43 | Medium |
| J. Shared test code | 59 | 293 | Low |
| K. Wait helpers and similar in tests | 4 | 35 | Medium |
| L. Waits for you | 17 | 83 | See below |

**A. Files that nothing uses.** The largest is `app/tmp/full-r8-config.txt` (1,233 lines), a report of an old build. Next is `bookmarkfoldercsvjson.json` (397 lines) in the test resources, a test data file that no test reads. The rest is `bookmarkcsvjson.json`, seven unused drawings, two SVG files, two theme files and four Kotlin files.

**B. Build files, style rules, manifest.** 300 lines are in `config/detekt/detekt.yml`: 89 rules that are switched off, 13 rules that can never run here, and old comments. The rest is unused libraries, repeated default settings, and a Wi-Fi permission that nothing uses.

**C. CI steps.** The largest are the signing steps in two workflows that only make debug builds. In Android Build, the unit test step repeats the work of the screenshot step after it.

**D. WorkManager.** The app includes this library, but its only worker is commented out. The four parts only work as one change: `utils/worker.kt`, `app/build.gradle`, `gradle/libs.versions.toml` and the start-up entry in the manifest.

**E. Two collections that cannot be opened.** "Most visited" and "Recently viewed" are built, but no screen links to them. Do you still want them? If so, keep this group.

**F. Dead code in the app.** Mostly in `StorageServiceImpl.kt` (105 lines, 65 of them commented-out sample code), then functions without a caller in the two repositories, the DAOs and the view models.

**G. Duplicates and wrappers.** The thin line between rows is written out by hand 14 times (57 lines, without the copy in the search header). The search header exists twice (34). The folder sheet has two versions (27). The small icon button is written out four times.

**H. Three changes to test first.**
- The bookmark row exists four times: Recents, Search, a folder and a collection (38 lines).
- `OpenGraphunfurlExtension.kt` copies the page download of the library it uses, and the Add form has its own copy of the preview fetch (70 lines). No test covers this, so write one first.
- A saved "last folder" setting is never read (9 lines). Three tests use it and must move to another setting.

**I. Settings of the release build.** 40 lines of `proguard-rules.pro` repeat rules that a library brings itself. The `profileable` entry in the manifest is on in release builds although the build file switches it off. Test a real release build after this change.

**J and K. Shared test code.** 28 test files each set the same Android version (82 lines); one line in `robolectric.properties` can do it. The other places are copied helpers. Two more test files repeat it, but the test list removes all their tests.

**L. Waits for you.** These lines look as unneeded as the rest, but they touch sign-in, the cloud copy or deleting:

| Place | Lines |
|---|---|
| An upload of all bookmarks that nothing calls: `BookmarkRepository.kt`, `StorageServiceImpl.kt`, `StorageService.kt`, `BookmarkViewModel.kt` and their interfaces | 53 |
| Setting the signed-in user, written out in both repositories | 8 |
| A count query at each sign-in whose answer is only logged, `StorageServiceImpl.kt:108-111` | 6 |
| `deleteFolder(folder)`, never called | 3 |
| Test versions of these functions, `FakeRepository.kt` | 6 |
| An account label that is never shown, in Settings | 5 |
| The parent folder stored twice for an undo | 2 |
| Uploads that fail without a trace, `StorageServiceImpl.kt:145-157`, and the step after sign-in, `TasselNavDisplay.kt:166` | 0 |

Decide on bugs 1 and 2 before you remove the unused upload: their repair may need it.

## 3. What looks like slop but stays?

A second agent tried to prove that each finding is needed. It succeeded for these:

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
| `pr_check.yml`, the whole workflow | It builds the app a second time, but only it posts the result on the pull request. Do you still want that comment? |
| `toggleFavoriteStatus`, `BookmarkViewModel.kt:268-270` | Will there be a star button? See bug 23. |
| Upload of all folders, `FolderRepository.kt:47-54`, `StorageServiceImpl.kt:134-144` | The repair of bug 2 may need it |
| Largest width of the bar buttons, `ToggleViewButton.kt:93, 269-270` | It was planned but has no effect. Repair or remove? |
| Info style of the notice, `Notice.kt:30` | The approved design has an "Offline" notice that is not built |

## 4. Which real bugs were found?

The agents reported 161 bugs. Many were the same bug seen from several files. I opened the code behind them and kept the 41 below; I left out what I could not confirm and what is very small. **Shown** means that the code itself shows the fault. **Likely** means that the code points to it, but only a run can prove it. No bug was reproduced in the running app.

### Bugs that lose or change saved data

**Only for people who sign in:**

1. **Deleted bookmarks and folders come back.** Shown. `BookmarkRepository.kt:61-65`, `FolderRepository.kt:99-102`. Delete a bookmark, sign out, sign in: it is back. The app never deletes anything in the cloud.
2. **Signing in uploads nothing.** Shown. `AccountViewModel.kt:71`. Save links while signed out, then sign in. The links stay on this phone only, although `ShareViewModel.kt:159-160` counts on a "next sync". Moving any bookmark later does upload the bookmarks, but not the older folders.
3. **Two phones overwrite each other's folders.** Shown. `Folder.kt:23`, `StorageServiceImpl.kt:155`. Each phone numbers its folders 1, 2, 3, and that number is also the name in the cloud. Make "Work" on one phone and "Recipes" on another: the later one replaces the first, and bookmarks end up in the wrong folder.
4. **Signing in resets what you have read.** Shown. `StorageServiceImpl.kt:248-260`, `BookmarkRepository.kt:143`. For each uploaded bookmark, the read mark, the favorite mark, the open count and the last opened time go back to empty.
5. **A slow upload undoes a newer change.** Shown. `BookmarkRepository.kt:97-102`. Save a link on a slow connection and delete or edit it before the upload ends. The app then writes the old copy back.
6. **An edit made while signed out is lost at the next sign-in.** Shown. `NewBookmarkViewModel.kt:286-293`, `BookmarkRepository.kt:142-143`. The edited bookmark still counts as uploaded, so the old cloud copy replaces it. If the link itself was edited, the old link comes back as a second bookmark with the same id.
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
17. **After one failed read or write, settings are not saved until the app restarts.** Likely. `AppStateSync.kt:37-46`. The error is logged and the saving is not started again.

`AppStateStoreTest.stored_settings_come_back_and_unkept_state_does_not` failed in 3 of 10 baseline runs. It was seen as a sign of bug 16.

- **Settled:** bug 16 is real in the code, and this test cannot show it. The test starts without a file, so there is no old value to put back.
- **Likely:** the test disturbs itself. It opens the file every 20 ms, and Windows does not let the library replace a file that is open. The failed write then stops the saving (bug 17), and the test waits until its time is up.
- **Not settled:** nobody caught that failed write in a failing run. To settle it, print the app's log when the test fails. To prove bug 16, write a test that starts with a stored value and holds back the second read.

### Faults that you can see

| # | What happens | Where | Certainty |
|---|---|---|---|
| 18 | A refused save shows "couldn't write to this phone's storage", also when the real reason is that the link is already saved | `AddNewBookmarkScreen.kt:168-171` | Shown |
| 19 | For a page without a picture, the text "null" is saved as the address of the picture | `NewBookmarkViewModel.kt:424-425` | Shown |
| 20 | Some valid links are refused, for example with a `\|` or an accented letter in the host | `LinkCheck.kt:30-33` | Likely |
| 21 | After a move to a folder made during the search, the result still says "Home" | `BookmarkViewModel.kt:91-97` | Shown |
| 22 | The "went to Home" message after an undo appears again each time the screen returns | `FolderMoveController.kt:131`, `RecentsScreen.kt:180-184` | Shown |
| 23 | Favorites is always empty, because no button stars a bookmark | `BookmarkViewModel.kt:268`, `SmartCollection.kt:71` | Shown |
| 24 | When Undo of a move fails, nothing tells you | `FolderMoveController.kt:134-136` | Shown |
| 25 | Opening a link crashes when no app can open it | `RecentsScreen.kt:317` and three more screens | Likely |
| 26 | The seven-day limit of the "This week" list is set when the list opens and does not move | `BookmarkRepository.kt:172` | Shown |
| 27 | Search marks each word, but only finds the words together and in that order | `SearchText.kt:23-30`, `BookmarkRepository.kt:39` | Shown |
| 28 | In the share window, the folder sheet disappears at once and does not slide away | `ShareSheet.kt:85` | Shown |
| 29 | While other folder sheets slide away, their content is already empty | `FolderBottomSheet.kt:101-109`, `FolderSheetController.kt:211-214` | Shown |
| 30 | Cancel while a folder is being made: the folder is made anyway and the whole sheet closes | `FolderSheetController.kt:138-145, 181-183` | Shown |
| 31 | The sheet says "Move the bookmarks" when only folders are moved | `FolderSheetModel.kt:204` | Shown |
| 32 | On a wide window, Home without bookmarks says "Nothing filed yet" beside a list of folders | `FolderScreen.kt:450-457` | Shown |
| 33 | A bookmark without a title shows its address twice in a row when the app cannot read the host | `BookmarkCard.kt:206-223` | Shown |
| 34 | Moving bookmarks out of a collection offers no Undo; this may be a choice | `SmartCollectionViewModel.kt:68-70` | Shown |
| 35 | Each link preview downloads the page twice, and asks for the first part in a form that is not valid | `OpenGraphunfurlExtension.kt:17-20, 54` | Shown |

### Release, CI and tests

| # | What happens | Where | Certainty |
|---|---|---|---|
| 36 | **A local file is packed into local builds, although no code uses it.** Git ignores the file, so a build in CI does not have it. | `app/src/main/assets`, `.gitignore:20` | Shown |
| 37 | Manual Release always stops, because a secret that it needs does not exist. The signing secrets have other names too, so the APK would be left out. | `manual-release.yml:50, 76-79, 100` | Shown |
| 38 | Each release has version code 1 and name 1.0, whatever version you type in. Android cannot tell two releases apart. | `app/build.gradle:66-67`, `manual-release.yml:92` | Shown |
| 39 | A manual PR check builds the chosen branch, not the pull request, but posts the result on the pull request | `pr_check.yml:24-25, 100` | Shown |
| 40 | Four tests always wait their full five seconds, because they compare a set with a list | `FolderViewModelTest.kt:344`, `FolderMoveUndoTest.kt:183` | Shown |
| 41 | The style check skips three Kotlin files | `buildscripts/detekt.gradle:11` | Shown |

## 5. How was this done, and what are the limits?

- **48 agents:** 27 read all 206 files in full, 4 searched across files for repeats, and 17 tried to prove each finding needed.
- **283 findings:** 267 were judged not needed, 9 needed and 7 unsure. Many described the same lines, so I merged them.
- **Counting:** each line counts once. For a duplicate, one copy stays, and the count is what is left after the merge. For merges the number is therefore an estimate.
- **Overlap with the test list:** five findings are not counted here, because the test list already covers those lines.
- **Checked:** a script found the quoted text of every place in its file at commit `e57ed66`. I read the code of every medium-risk finding, nearly all the others, and every bug above.
- **Main limit:** the findings come from reading. Nothing was removed, built or run to test them. Each group still needs a build, the full test suite and the screenshot check after its removal.
