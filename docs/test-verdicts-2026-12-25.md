# A verdict on every test, 2026-12-25

**The evidence supports deleting 33 of 328 tests, about 1 in 10. It does not support half.** The time is not in the number of tests. Deleting saves about 1.6 s a run; mending four waits and one sleep saves about 23 s.

| Verdict | Tests | Share | Meaning |
|---|---|---|---|
| Good | 20 | 6% | It caught a real mistake in the last 30 days. Never delete it. |
| Keep | 249 | 76% | It guards something that no other test was shown to guard. |
| Trim | 26 | 8% | The test stays, but a part of it is waste or cannot fail. |
| Delete | 33 | 10% | It guards nothing, or a named test catches the same mistake. |
| **All** | **328** | | |

Four of the trims also caught a real mistake, so 24 tests have proof of a catch.

Each test, with its reason, is in [test-verdicts-2026-12-25.json](test-verdicts-2026-12-25.json). This page shows every good, trim and delete, and the keeps that need a word.

## What the owner decided

Six tests waited for your word. **You approved all six on 2026-12-27, and they are done.** Four of them touch sign-in:

- Delete `LoginScreenTest.noEmailPathAndNoAddressIsShown`, which checks that the old email sign-in is gone.
- Delete `LoginScreenshotTest.loginDark`, a dark picture of the sign-in screen that two other pictures cover.
- Mend `BookmarkViewModelTest.test that repository makes call to isUserSet`, so that it checks the real sign-in rule.
- Mend `GoogleIdTokenSourceTest.anyOtherCredentialFails`, so that its check of a foreign credential can fail.

Two guard the deletion of your bookmarks:

- Delete `RecentsScreenTest.aDeletedBookmarkIsNamedInTheSnackbarAndCanBeUndone`, which checks the message and the Undo after a delete.
- Delete `SwipeBoxTest.theThresholdIsThreeQuartersOfTheWidth`, which holds how far you must swipe before a bookmark is deleted.

None of them changes the app.

**About the swipe test:** it was the only check of the exact limit. It went only after new tests took its place: they go red for a limit of 65% and for one of 85%.

**The rule.** A test waits when its delete or trim takes away or changes a check of sign-in, or a check of the deletion of your data or its Undo. **A trim that keeps every check and only mends a wait or a setup does not wait.** I looked through all 33 deletes and 26 trims with it:

- These trims touch a deletion or its Undo, but keep every check, so they can go ahead: the three tests of FolderViewModelTest that delete a folder, `ShareViewModelTest.close_sends_the_final_bookmark_once_and_undo_sends_nothing` and `SwipeBoxTest.aShortSwipeSnapsBackAndDoesNothing`.
- `ShareViewModelTest.a_restored_process_shows_the_same_bookmark_and_writes_nothing` loses only a check of a first start. Its check of Undo stays.
- A move deletes nothing, so a test of the Undo of a move does not wait.
- `ShareSheetScreenshotTest.failedDark` shows an Undo button, but it guards only how the card looks. ShareSheetTest checks the button, and it stays.
- One exception: the mend of `GoogleIdTokenSourceTest.anyOtherCredentialFails` changes only a setup, but it waited for you too, because it decides what a sign-in check can see.

## What was done on 2026-12-27

This page keeps the verdicts as they were decided. The line numbers in it, and in its claims, are those of commit `ce267d8`, before the work.

- **All 33 deletes are done**, the four that waited for you included.
- **All 26 trims are done**, the two that waited for you included.
- **The five long waits are gone.** A wait of FolderViewModelTest or FolderMoveUndoTest that never comes true now fails.
- **AppStateStoreTest is mended.** It read the settings file while the library replaced it. Windows refuses to replace a file that is open, and the sync stops for good at a write that fails. The log of a failing run shows the refused move. The test now reads on the thread that writes.
- **295 tests are left** of the 328: 294 in the unit suite and one for a device. New tests are not counted here. Before the last six, the suite took 38.2 s in one run after the work, against 154.9 s in one run before it. Other work on the PC made times vary a lot (the ten runs of the baseline had a median of 72.8 s), so this is not the measure of the gain.
- **The final suite has 586 tests**, because the cloud sync and the bug fixes brought new ones. Ten runs in a row passed at `2c8599c`.
- **The time is measured on an earlier commit.** With both suites in turns, 8 runs each, the old one had a median of 50.0 s and the new one, then 562 tests, 34.3 s (`015eb7b`). The same comparison of the final code, 6 runs each on a PC that other work kept busy, gave 58.1 s and 56.1 s. Single runs took from 41 to 141 s, so it neither confirms nor refutes the gain. No test class is more than about a second slower than in the ten runs of `e48cd53`.

Seven tests have a new name. Six were trimmed. The seventh, `loadingABookmarkPutsItsLinkInTheForm`, is a good test: the form reset that its second half called is gone from the app, so that half went, and the check that caught the mistake stays.

| Old name | New name |
|---|---|
| `FolderSheetControllerTest.one_bookmark_reads_singular_and_errors_clear` | `errors_clear` |
| `FolderViewModelTest.moving_from_recents_moves_every_selected_bookmark` | `the_move_sheet_names_the_place_the_bookmarks_come_from` |
| `ScreenStateRestoreTest.recents_selection_and_query_come_back` | `recents_selection_comes_back` |
| `NewBookmarkViewModelTest.testResettingFormStateafterLoading` | `loadingABookmarkPutsItsLinkInTheForm` |
| `ShareSheetTest.loading_shows_the_placeholder_and_the_full_link_and_no_made_up_bookmark` | `loading_shows_the_placeholder_and_the_full_link` |
| `ShareSheetTest.the_longest_title_and_link_are_shown_whole` | `the_longest_title_and_link_are_read_whole` |
| `BookmarkViewModelTest.test that repository makes call to isUserSet` | `a cold start while signed in points the cloud store at that person` |

Five more tests were kept or trimmed and later replaced, when the cloud sync changed the code that they checked. The JSON file has them under their new names, with the old name in `replaces`.

| Old test | What checks it now |
|---|---|
| `MigrationTest.migrate1To4KeepsEveryRow` | `from1`, up to database version 5 |
| `MigrationTest.migrate3To4KeepsEveryRow` | `from3`, up to database version 5 |
| `MigrationTest.roomOpensMigratedFileThroughDaos` | `the_builder_of_the_app_opens_an_old_file_and_keeps_it` |
| `AccountViewModelTest.aPickedAccountSignsInToFirebaseAndTheCloudStore` | `aPickedAccountSignsInToFirebase`; CloudSyncTest checks what reaches the cloud |
| `BookmarkViewModelTest.a cold start while signed in points the cloud store at that person` | `CloudDeleteTest.a_delete_made_offline_is_sent_later_also_after_the_app_was_closed`: the next start writes to that person's cloud |

**Do the tests still catch mistakes?** I broke the app on purpose, watched the tests and put the app back. All five mended waits, 18 other trimmed tests and the tests that cover 18 of the deletes went red. Only `ShareSheetTest.the_loading_card_is_still` was not tried among the trims. No deleted test had to come back. The two sign-in tests that waited for you also go red: one when no part of the app points the cloud store at the person at a cold start, the other when the app no longer checks the type of a credential. Three places point the cloud store at the person, so the first test sees it only when all three stop.

**What the work showed about the app, now mended.** A row that was held still before the finger lifted was edited or deleted from about 55% of its width, not 75%. In that case Compose takes the nearest end and does not ask for the app's limit. The old short swipe test held the row still too, so it could not see this. A row that was slowly taken back could act from even less. Since `570e05f` the 75% count for each slow release. A fling, which is any release faster than 125 dp a second, still acts from a shorter distance, as before.

## Time: deleting against trimming

| Work | Saved per run | Share of the median run (72.8 s) |
|---|---|---|
| Delete 33 tests | about 1.6 s at most | 2% |
| Mend 5 tests that wait for a fixed time | about 23 s | 32% |
| The other 21 trims | almost nothing | |

- The times of single tests come from one saved run, the last of ten. That run was the fastest (50.8 s), so there the 23 s are 46%.
- The 23 s hold in all ten runs: the three classes never took less than 15.3, 5.1 and 3.0 s.
- Of the 1.6 s, 0.9 s is one test that also pays for starting its class. Part of that may move to another test.
- CI runs the whole suite twice today, so there the saving counts twice until that is changed.
- These times leave out the pictures. The 47 screenshot tests take and compare no picture in a plain run. Four of the deletes are screenshot tests, so they save more in the CI step that draws the pictures; that was not timed.
- These are sums of saved times, from before the work.

**The cause of the longest waits, now mended.** Three tests in FolderViewModelTest and one in FolderMoveUndoTest waited until a selection equals a list. The app holds the selection as a set, and a set never equals a list. So each test waited its full 5 seconds and then went on. The saved times are 5.01 to 5.04 s each.

I looked for other fixed waits in the unit tests and found only one more: SearchViewModelTest sleeps 0.1 s five times. Leave it: that wait keeps the tests steady, and nobody has shown a safe shorter one. AppStateStoreTest cost 10 s, but only when it failed.

## Good: 20 tests

**Strong: the mistake was in older code, or came in with a later change.**

| Test | What it caught |
|---|---|
| `FolderSheetScreenshotTest.moveSheetLight` | Local agent session, 2026-11-30: the current folder in the path had lost its side padding, minutes after the change that caused it. Fixed in the app in 799b3b6; the saved image did not change. |
| `FolderSheetScreenshotTest.moveSheetDark` | Local agent session, 2026-11-30: the current folder in the path had lost its side padding, minutes after the change that caused it. Fixed in the app in 799b3b6; the saved image did not change. |
| `NewBookmarkFormRaceTest.every_edit_form_shows_the_bookmarks_own_folder` | CI run 49019924277, 2026-12-12: the edit form could keep folder Home and no edit id, so saving an edit made a copy in Home. Fixed in the app in c5d72bb. |
| `NewBookmarkViewModelTest.loadingABookmarkPutsItsLinkInTheForm` | Local agent session, 2026-11-30: right after a bookmark was loaded for editing, the link in the rebuilt form was empty. The test failed there, before it came to the reset. Fixed in the app in 776349e, which reads the link straight from its field. |
| `NewBookmarkViewModelTest.editing_a_bookmark_saves_it_in_its_own_folder` | Local agent session, 2026-12-02: failed on and off with folder 1 instead of 20. It was first taken for a flake; it was the same bug that c5d72bb fixed ten days later. |
| `SearchScreenTest.aSwipePastTheThresholdDeletesTheResult` | Local agent session, 2026-11-30: a fast swipe did not delete the row. The fault was in older app code. Fixed in eb4389a. The gesture in the test was changed too. |
| `SearchScreenshotTest.searchLight` | Local agent session, 2026-12-13: failed on and off because the search field sometimes opened without focus. Fixed in the app in 05c8ebe; the same commit made the test wait for a settled screen. |
| `SearchScreenshotTest.searchDark` | Local agent session, 2026-12-13: failed on and off because the search field sometimes opened without focus. Fixed in the app in 05c8ebe; the same commit made the test wait for a settled screen. |
| `SearchScreenshotTest.searchEmptyLight` | Local agent session, 2026-12-13: failed on and off because the search field sometimes opened without focus. Fixed in the app in 05c8ebe; the same commit made the test wait for a settled screen. |

**Weaker: the test and the code were written together, and the test caught the mistake before the work was done.**

| Test | What it caught |
|---|---|
| `NewBookmarkViewModelTest.aChangedTitleIsSavedAndTheFolderKept` | Local agent session, 2026-11-30: failed in the same run on the same rebuilt form as aChangedLinkIsSaved. Fixed in the app in 776349e. |
| `NewBookmarkViewModelTest.aChangedLinkIsSaved` | Local agent session, 2026-11-30: an edit that changed the link did not end up under the new link; the old bookmark stayed behind. Fixed in the app in 776349e. |
| `RecentsScreenTest.atDoubleFontSizeTheControlsKeepTheirTargets` | Local agent session, 2026-11-30: the menu and search buttons were 40 dp high, below the 48 dp a finger needs. Fixed in the app in fe7e7c2. |

Eight tests of ShareSheetTest caught one mistake together. Local agent session, 2026-11-30: the background behind the share card merged the card into one spoken item, which broke 11 tests of this class at once. Fixed in the app in 8b1ee61.

- `ShareSheetTest.saved_card_names_the_folder_the_page_and_both_actions`
- `ShareSheetTest.a_failed_preview_still_says_saved`
- `ShareSheetTest.no_link_says_not_saved_quotes_the_text_and_offers_close`
- `ShareSheetTest.a_failed_save_offers_try_again`
- `ShareSheetTest.a_saved_status_is_announced_politely`
- `ShareSheetTest.a_not_saved_status_is_announced_at_once`
- `ShareSheetTest.a_tap_on_the_scrim_closes_and_a_tap_on_the_card_does_not`
- `ShareSheetTest.a_settled_card_closes_after_the_pause_and_a_touch_starts_it_again`

Two of the eight were one test then; `958ba02` split it. Four more of the 11 are in the trim list.

FolderViewModelTest also showed a real crash on 2026-11-30, fixed in `775a5aa`. The crash came from the shared set-up while its tests passed, so no single test gets the credit.

## Delete: 33 tests

I opened each test and asked which change to the app would turn it red, and which test that stays catches that change. The verdicts are from reading the code; 18 of the deletes were tried later by breaking the app. No test in the last column is on the delete list.

| Test | Why it can go | What would turn it red | What still catches it |
|---|---|---|---|
| `DatabaseEntityReadWriteTest.writeUserAndReadInList` (the device copy) | A copy, for a device, of the same test on the PC. No CI job runs it. | Saving a bookmark or reading it by id breaks. | `NewBookmarkViewModelTest.aLinkThatAnotherBookmarkHasIsRefusedAndNothingChanges` |
| `BookmarkViewModelTest.bookmark count follows added bookmarks` | It tests countBookmarks, which no screen or other app code calls. | For the app: saving or reading a bookmark breaks. (A broken countBookmarks would go unseen, but nothing uses it.) | `NewBookmarkViewModelTest.aLinkThatAnotherBookmarkHasIsRefusedAndNothingChanges` |
| `BookmarkFormScreenshotTest.editBookmarkDark` | Each part of the picture is in another picture, and no colour of the form depends on Edit. Delete edit_bookmark_dark.png too. | A dark colour of the form, or the layout of Edit, changes. | `BookmarkFormScreenshotTest.addBookmarkDark`, `BookmarkFormScreenshotTest.editBookmarkLight` |
| `ContrastTest.hairlineAndShadowContrastIsReported` | It checks nothing: it only prints four numbers. Move its comment to pairs(), because it says why these pairs have no limit. | None. | Nothing to catch |
| `DatabaseEntityReadWriteTest.writeUserAndReadInList` | A template test: save one row, read it back. | Saving a bookmark or reading it by id breaks. | `NewBookmarkViewModelTest.aLinkThatAnotherBookmarkHasIsRefusedAndNothingChanges` |
| `ElevationOverlayTest.darkThemeHasNoElevationOverlay` | The rest of it tests arithmetic of the Material library. | The surface tint gets another colour than the surface. | `ThemeSchemeTest.darkSchemeIsTheApprovedTokens` |
| `ElevationOverlayTest.lightThemeHasNoElevationOverlay` | The rest of it tests arithmetic of the Material library. | The surface tint gets another colour than the surface. | `ThemeSchemeTest.lightSchemeIsTheApprovedTokens` |
| `FolderBottomSheetTest.move_mode_shows_its_title_subtitle_crumbs_and_confirm` | It draws the same state as a screenshot test. | The move sheet loses its title, subtitle, path or button. | `FolderSheetScreenshotTest.moveSheetLight`, `FolderBottomSheetTest.choose_mode_shows_its_title_subtitle_and_confirm` |
| `FolderBottomSheetTest.a_folder_without_a_real_name_reads_untitled` | It repeats the name rule, then reads back a label that the test itself passed in. | A folder with no real name no longer reads "Untitled folder". | `FolderSheetControllerTest.opening_in_a_folder_lists_its_subfolders_with_counts` |
| `FolderMoveUndoTest.a_move_records_the_folder_each_bookmark_came_from` | Undo uses the same record and fails when it is wrong. | A move remembers the wrong earlier folder. | `FolderMoveUndoTest.undo_puts_each_bookmark_back_in_its_own_folder` |
| `FolderSheetControllerTest.a_sheet_opened_only_to_create_closes_after_creating` | The same steps run through the screen model. | The create sheet stays open, or creates in the wrong folder. | `FolderViewModelTest.the_create_action_makes_a_folder_in_the_folder_on_screen` |
| `FolderSheetControllerTest.folders_being_moved_are_not_offered_as_targets` | The other test is stricter: it also checks that other folders are still there. | A folder is offered as a place to move itself to. | `FolderViewModelTest.selected_folders_are_not_offered_as_targets` |
| `FolderSheetControllerTest.names_read_home_and_untitled_folder` | Every case is also in the covering test. | Home or untitled folders get a wrong name. | `FolderSheetControllerTest.opening_in_a_folder_lists_its_subfolders_with_counts` |
| `FolderSheetControllerTest.a_folder_that_no_longer_exists_falls_back_to_home` | It takes the same path through resolvePath as the covering test, only at the first folder. It does not reach the last fallback, because a sheet that opens already has Home as its path. | A folder that no longer exists shows an error, or stays the folder on show. | `FolderSheetControllerTest.deleting_the_shown_folder_and_its_parent_falls_back_to_home` |
| `FolderStackTest.entries_below_the_folders_are_never_touched` | It takes the same path through the code, with one more screen below. | Going up also removes a screen below the folders. | `FolderStackTest.up_from_a_folder_pops_one_entry_like_back` |
| `FolderViewModelTest.the_list_state_follows_a_new_subfolder` | The covering test does the same steps and makes the same check, plus one more. | The list of subfolders no longer follows the database. | `FolderViewModelTest.the_folder_list_shows_a_new_subfolder_without_a_refresh` |
| `LoginScreenTest.noEmailPathAndNoAddressIsShown` **(you approved it)** | It checks that the removed email sign-in is gone. The screen gets no address that it could show. | A button with the exact words "Sign in with Email", or a text with "@", shows. | `LoginScreenTest.readyOffersOneButtonAndSaysWhatIsSynced` |
| `LoginScreenshotTest.loginDark` **(you approved it)** | Each part of the picture is in another picture, and no colour of the screen depends on this state. Delete login_dark.png too. | A dark colour of the sign-in screen, or the layout or words of its first state, changes. | `LoginScreenshotTest.loginErrorDark`, `LoginScreenshotTest.loginLight` |
| `NavChromeTest.aSwipeFromTheEdgeOpensTheDrawer` | The drawer is built inside the test, so the swipe tests the Material library. | The drawer loses its "Tassel" title. | `RecentsScreenshotTest.navDrawerLight` |
| `NewBookmarkViewModelTest.testLoadingBookmarksForEditing` | Three stronger tests load a bookmark the same way. It failed five times on 2026-11-30, and none is a proven catch. Four failures came before 776349e, the commit that brought in the bug that c5d72bb fixed: one was a set-up error, and three read an empty link because the test did not wait for the bookmark. The fifth, after that commit, read folder Home; it may be an early sign of the bug, but that is not proven. | The edit form loads a wrong link, title or folder. | `NewBookmarkViewModelTest.loadingABookmarkPutsItsLinkInTheForm`, `NewBookmarkViewModelTest.theEditRouteLoadsTheBookmarkIntoTheFields`, `NewBookmarkViewModelTest.editing_a_bookmark_saves_it_in_its_own_folder` |
| `NewBookmarkViewModelTest.empty_and_duplicate_names_are_refused` | The same two rules and messages are tested where they live. | A blank or a repeated folder name is accepted. | `FolderSheetControllerTest.a_blank_name_is_refused_and_nothing_is_created`, `FolderSheetControllerTest.a_name_a_sibling_already_has_is_refused_ignoring_case_and_spaces` |
| `NewBookmarkViewModelTest.addition_isCorrect` | The template test: 2 + 2 is 4. | None. | Nothing to catch |
| `RecentsScreenTest.aDeletedBookmarkIsNamedInTheSnackbarAndCanBeUndone` **(you approved it)** | The covering test does the same with the real screen model. | The message names the wrong bookmark, or Undo does nothing. | `DeleteUndoOnceTest.aSecondDeleteOffersToUndoOnlyItself` |
| `SearchTextTest.a_term_is_found_in_any_case` | The covering test needs the same rule. | Search marks become case-sensitive. | `SearchTextTest.each_term_of_the_query_is_found` |
| `SearchTextTest.a_match_is_black_and_underlined` | The covering test makes the same three checks on the real row. | A match loses its bold or underline. | `SearchScreenTest.matchedWordsAreBlackAndUnderlinedAndEachRowNamesItsFolder` |
| `ShareSheetScreenshotTest.failedDark` | Each part of the picture is in another picture, and no colour of the card depends on the preview. Delete share_sheet_failed_dark.png too. | A dark colour of the saved card, or the layout or words of the card with no preview, changes. | `ShareSheetScreenshotTest.savedDark`, `ShareSheetScreenshotTest.failedLight` |
| `SharedLinkTest.a_link_alone_is_itself` | The covering test shares the same link and checks the saved result. | A plain shared link is changed. | `ShareViewModelTest.a_shared_link_is_saved_once_before_the_preview_and_survives_leaving` |
| `SwipeBoxTest.theThresholdIsThreeQuartersOfTheWidth` **(you approved it)** | It repeats a constant. Delete it only together with the change to aShortSwipeSnapsBackAndDoesNothing in the trim list. | The swipe limit is not exactly 75%. After the trim, the short swipe test sees a limit below about 65%. No other test of the class sees a limit that is too high. | `SwipeBoxTest.aShortSwipeSnapsBackAndDoesNothing`, `SwipeBoxTest.aSwipeRightPastTheThresholdEdits` |
| `SwipeBoxTest.aRowWithoutActionsOffersNone` | The covering test makes the same check on the real screen. | A row with no actions still offers an empty list to a screen reader. | `RecentsScreenTest.inSelectionModeARowNeitherSwipesNorOffersItsActions` |
| `ThemeChoiceTest.noFileGivesSystem` | The covering test also starts with no file. | The theme no longer starts as "follow the system". | `AppStateStoreTest.an_empty_file_gives_every_default`, `ThemeChoiceTest.aDamagedFileGivesSystemWithoutThrowing` |
| `TransformRestoreTest.saveable_state_comes_back_on_a_handle_restored_from_its_bundle` | A flaky test (it failed CI run 49046885836) of one small function that real screens also use. Keep the helper recreated() in a file of its own: other tests call it. | Saved screen state no longer comes back. | `ScreenStateRestoreTest.a_folder_selection_comes_back`, `ScreenStateRestoreTest.the_typed_form_comes_back_and_the_route_is_not_applied_again` |
| `TransformRestoreTest.a_fresh_handle_gives_the_default` | It reads back an empty text that the test itself wrote. | A first start with no saved state crashes. | `ScreenStateRestoreTest.a_folder_selection_comes_back` |
| `WideWindowScreenshotTest.wideWindowDark` | Each part of the picture is in another picture. Delete wide_window_dark.png too, and correct "in both themes" in the class comment. | A dark colour in the two panes or the bottom bar changes. | `WideWindowScreenshotTest.wideWindowRailDark`, `FolderScreenshotTest.foldersDark` |

The deletes come with four conditions:

1. Change the drag in `SwipeBoxTest.aShortSwipeSnapsBackAndDoesNothing` first, then delete the threshold test.
2. Keep the helper `recreated()` when TransformRestoreTest goes.
3. Six deletes lean on screenshot tests: `FolderBottomSheetTest.move_mode_shows_its_title_subtitle_crumbs_and_confirm`, `NavChromeTest.aSwipeFromTheEdgeOpensTheDrawer`, `BookmarkFormScreenshotTest.editBookmarkDark`, `LoginScreenshotTest.loginDark`, `ShareSheetScreenshotTest.failedDark` and `WideWindowScreenshotTest.wideWindowDark`. That cover works only when `:app:verifyRoborazziDebug` runs, which CI does. In a plain test run, 44 of the 47 screenshot tests stop before they build their screen, and the 3 in SearchScreenshotTest build it but take no picture. So a plain run on the PC would miss those mistakes.
4. Change BookmarkViewModelTest before the app code that it checks. Delete `bookmark count follows added bookmarks` before `S059` of the [slop audit](slop-audit-2026-12-25.md) and the places that go with it. Mend `test that repository makes call to isUserSet` before `S067` and `S068`.

## Trim: 26 tests

A trimmed test that gets a new name needs the same new name in the JSON file, or the checker counts it as gone.

**Stop a fixed wait (5)**

| Test | Why | What to change |
|---|---|---|
| `FolderMoveUndoTest.recents_shows_the_move_then_undo_puts_each_bookmark_back` | The wait compares a Set with a List, which is never equal, so it always runs to its 5 s limit. The rest of the test is needed. | FolderMoveUndoTest.kt line 183: change listOf(101L, 102L) to setOf(101L, 102L). Also make awaitRecents fail when its time runs out. |
| `FolderViewModelTest.undoing_a_delete_restores_the_folder_under_its_parent_with_its_bookmarks` | The wait compares a Set with a List, which is never equal, so it always runs to its 5 s limit. The rest of the test is needed. | In the shared helper selectFolder, FolderViewModelTest.kt line 344, change listOf(id) to setOf(id). One edit mends all three tests. Also make awaitState fail when its time runs out, so that a wait that can never end shows up. |
| `FolderViewModelTest.deleting_a_folder_moves_its_bookmarks_and_subfolders_up_and_undo_puts_them_back` | The wait compares a Set with a List, which is never equal, so it always runs to its 5 s limit. The rest of the test is needed. | In the shared helper selectFolder, FolderViewModelTest.kt line 344, change listOf(id) to setOf(id). One edit mends all three tests. Also make awaitState fail when its time runs out, so that a wait that can never end shows up. |
| `FolderViewModelTest.undoing_the_delete_of_an_empty_folder_changes_no_other_folder` | The wait compares a Set with a List, which is never equal, so it always runs to its 5 s limit. The rest of the test is needed. | In the shared helper selectFolder, FolderViewModelTest.kt line 344, change listOf(id) to setOf(id). One edit mends all three tests. Also make awaitState fail when its time runs out, so that a wait that can never end shows up. |
| `ShareFolderMoveSyncTest.a_folder_change_moves_the_bookmark_and_sends_nothing_to_the_cloud` | Guards a real fix (348766b), but sleeps a fixed 3 s. Its synced check cannot fail either, because the bookmark starts out not synced. | Replace Thread.sleep(UPLOAD_WAIT_MS) on line 75 and its constant by a loop that joins the child jobs of scope until none is left. Create bookmark 7 with synced = true. Rewrite the comment on line 74 to say why the test waits. |

**Make a check that can fail (10)**

| Test | Why | What to change |
|---|---|---|
| `BookmarkViewModelTest.test that repository makes call to isUserSet` **(you approved it)** | It says nobody is signed in and only checks that a question was asked. No other test covers the real rule: a cold start while signed in must point the cloud store at that person. So it is mended, not deleted. | In createDb, before line 63, let the accountService mock answer hasUser() with true and getUserId() with "uid". On line 114 verify setUserId("uid") in place of isUserSet(). Rename the test to say so. |
| `FolderBottomSheetTest.rows_and_chevrons_keep_48dp_targets_at_double_font_size` | The arrow half is a real check. The row half uses touchBoundsInRoot, which is padded up to 48 dp and cannot see a small row. | Lines 193-200: check each radio button with assertHeightIsAtLeast(48.dp) and assertWidthIsAtLeast(48.dp). Keep lines 201-209. |
| `GoogleIdTokenSourceTest.anyOtherCredentialFails` **(you approved it)** | The half with a damaged credential of the right type is needed. The half with a foreign type cannot fail: its data is empty, so it gives Failed even without the type check. | Line 52: give the credential "other.type" the valid data that aGoogleIdTokenCredentialGivesItsToken builds, in place of the empty Bundle. |
| `NewBookmarkViewModelTest.startNew_at_home_reads_save_in_home` | Not a firm check today. It is meant to see that the form says "Home" and not the stored name "HOME", and no other test firmly checks that. But the form already starts at folder 1 with the label "Home", and the test does not wait for the database, so it can pass before the folder is read. Its sibling startNew_in_a_folder_saves_there failed on 2026-11-30 because it read the form too early (20 expected, 1 found). | The wait that the sibling got is not enough here, because the form starts at folder 1. Insert the folder Work (id 20) and call startNew(20) first, and wait with formWhen { it.folderLabel == "Work" }. Then call startNew(1) and wait with formWhen { it.folderLabel != "Work" } before lines 198-199. |
| `RecentsScreenTest.theControlsAreNamedAndImagesAreNotDescribed` | The half that checks the names of the menu, Add and Search buttons is needed. The image half cannot fail for a described favicon: neither test bookmark has one, so no image is drawn. | Give one test bookmark of this test a favIcon, and call awaitText("A page") before the image check on lines 137-142. |
| `ShareSheetTest.every_button_keeps_a_48dp_target_at_double_font_size` (caught a mistake) | It caught a real mistake, so it stays. But touchBoundsInRoot is padded up to 48 dp for any clickable item, so its size check cannot see a small button. | Lines 206-207: read the real size with getUnclippedBoundsInRoot(), as BookmarkFormScreenTest.kt lines 221-225 do, in place of touchBoundsInRoot. |
| `ShareSheetTest.the_longest_title_and_link_are_shown_whole` (caught a mistake) | It claims that long text is never cut, but the app cuts it on purpose since cf5d76b. The useful half checks that a screen reader still gets the whole title and link. | Delete the helper assertWhole (lines 228-237). In its place assert that a node with the full title and a node with the full link exist. Rename the test to the_longest_title_and_link_are_read_whole and drop the unused imports. |
| `ShareSheetTest.the_loading_card_is_still` (caught a mistake) | Its comment is wrong: Compose stops endless animations in tests, so a normal shimmer would pass. Line 319 repeats loading_shows_the_placeholder. | Cut line 319. Rewrite the comment on line 316: only a hand-written endless loop would keep this test busy. |
| `ShareViewModelTest.close_sends_the_final_bookmark_once_and_undo_sends_nothing` | The first half is needed: it is the only test that closing twice sends the bookmark to the cloud once. The Undo half cannot fail: Undo deletes the new bookmark, so an upload after it finds nothing to send. | Line 341: start undoRepo with a stored bookmark that has this link and a title, so that Undo keeps it and a wrong upload shows. Cut line 334, so that close() comes before the preview is in and must wait for it. |
| `SwipeBoxTest.aShortSwipeSnapsBackAndDoesNothing` | Needed, but a drag of 0.4 lets the 75% limit fall to 0.5 unnoticed. This change must come before theThresholdIsThreeQuartersOfTheWidth goes. | Line 105: change drag(0.4f) to drag(0.7f), then run the class. (Done, and the finger now lifts while it still moves: held still, a drag of 0.7 edited the row.) |

**Cut a spare line or half (11)**

| Test | Why | What to change |
|---|---|---|
| `FolderSheetControllerTest.one_bookmark_reads_singular_and_errors_clear` | The error half is the only check of clearError. The title half is covered by "Move 1 folder" in FolderViewModelTest. | Cut lines 198-200 and rename the test to errors_clear. |
| `FolderViewModelTest.moving_from_recents_moves_every_selected_bookmark` | Only its first half is needed: it is the only test that opening the move sheet from a screen model passes on the name of the place ("From Recents"). FolderSheetControllerTest checks those words only on a mode that it builds itself. The move itself is covered by a_failed_move_keeps_the_sheet_open_with_an_error_and_moves_nothing and by FolderMoveUndoTest. | Keep lines 58-60. Cut lines 57 and 62-68. Rename the test to the_move_sheet_names_the_place_the_bookmarks_come_from. |
| `FolderViewModelTest.the_create_action_makes_a_folder_in_the_folder_on_screen` | The only test of openCreateSheet and of the message "Folder created". But line 137 cannot fail, because line 136 already picks the folder by that parent, and line 131 only says line 130 again. | Cut lines 131 and 137 and the import assertNotEquals. FolderBottomSheetTest.create_mode_shows_its_title_subtitle_and_actions still checks the words "Create folder". |
| `NavChromeTest.signedOutTheDrawerHasNoSignOut` | Needed for the hidden Sign out. The drawer has no About row in any state. | Cut line 151. |
| `NavigationTest.every_route_is_registered_for_saving` | The loop is needed. The fixed number 7 only breaks when a route is added correctly. | Line 53: replace assertEquals(7, names.size) by assertTrue(names.isNotEmpty()). |
| `NewBookmarkViewModelTest.theEditRouteLoadsTheBookmarkIntoTheFields` | Needed, but line 327 repeats the wait above it. | Cut line 327. Line 330 becomes assertTrue(loaded!!.canSave). |
| `NewBookmarkViewModelTest.whileTheBookmarkLoadsTheFormIsLoadingAndCannotSave` | Needed, but line 350 repeats the wait above it. | Cut line 350. Line 351 becomes assertFalse(state!!.canSave). |
| `ScreenStateRestoreTest.recents_selection_and_query_come_back` | The selection half is the only one of its kind. The query half repeats SearchViewModelTest.a_restored_query_searches_again_by_itself, and the real database is not used by any check. | Cut lines 73 and 82 (the query). Replace the waits on lines 74 and 78 by awaitState on recentScreenState for the selection. Use FakeRepository in place of the database and drop the try/finally. Rename the test to recents_selection_comes_back. |
| `ShareSheetTest.loading_shows_the_placeholder_and_the_full_link_and_no_made_up_bookmark` (caught a mistake) | The first three checks are needed. The last one looks for a sample text that the share card cannot show. | Cut lines 142-145 and the import onAllNodesWithText. Drop _and_no_made_up_bookmark from the name. |
| `ShareViewModelTest.a_restored_process_shows_the_same_bookmark_and_writes_nothing` | Needed. Its last block starts from an empty state, so it tests a first start, which text_without_a_link_saves_nothing_and_two_links_save_the_first already does. | Cut lines 322-326. |
| `SmartCollectionScreenTest.theTitleAndTheCountShow` | Needed, but line 129 repeats the wait on line 127. | Cut line 129. |

## Keep: 249 tests

The first reader judged most of these needed. Later the texts of all 328 entries were compared with their tests in the source: 43 were corrected, and 7 of those also got another verdict (see "Where I changed the readers' verdicts"). The JSON file holds the corrected texts. The 43 screenshot tests that stay, five of them good, guard something only when `:app:verifyRoborazziDebug` runs. These need a word:

| Test | Why it stays |
|---|---|
| `AppStateStoreTest.stored_settings_come_back_and_unkept_state_does_not` | It was flaky: it failed in 3 of the 10 saved runs. The cause was its own reading of the file, which blocked the save on Windows. That is mended, and it is the only test that settings come back in a new process. |
| `AppStateStoreTest.the_file_the_library_writes_is_read_back_at_once_before_any_library_restore` | The only test that the app can read the settings file in the form in which it is really written. It read the file during writes too, and is mended in the same way. |
| `ExampleInstrumentedTest.useAppContext` | A template test with a worthless check, but it starts the real app class, which no PC test does. The second reader was unsure. It can go when a real start-up test replaces it. |
| `NavigationTest.each_folder_entry_has_its_own_view_model_and_popping_clears_it` | The only check that a folder opens as itself and not as Home (line 125). |
| `SelectionScopeTest.aCollectionSelectionStaysInItsEntry` | The part that looked spare is the only check that a collection opened again starts with nothing selected. |
| `SelectionScopeTest.aRecentsSelectionDoesNotShowInACollection` | The only test that long-presses a row in Recents. |
| `ThemeSchemeTest.lightSchemeIsTheApprovedTokens` | Mostly a copy of the colour table, but the only check of the colour used for selected text. It also covers a deleted ElevationOverlayTest test. |
| `ThemeSchemeTest.darkSchemeIsTheApprovedTokens` | The only check that the dark theme uses the dark colours in its Material scheme. It also covers a deleted ElevationOverlayTest test. |

**FolderViewModelTest, judged again.** Sixteen tests of this class were kept only because the class was on a list to always keep. That list was a wrong shortcut: no single test of this class caught a mistake. I read each one again. One is now a delete, two are trims, and these 13 stay, each for a change to the app that no other test that stays was found to catch:

| Test | The change that only it catches |
|---|---|
| `the_move_sheet_names_folders_as_folders` | FolderMoveController.open leaves the folders out of its count, or FolderSheetMode.Move.what counts them as bookmarks. |
| `confirming_with_no_folder_picked_does_nothing` | FolderMoveController.confirm falls back to the folder on show when confirmTarget() is null, so the sheet closes and reports a move although no folder was picked. |
| `bookmarks_already_in_the_target_close_the_sheet_without_an_error` | FolderMoveController.confirm calls sheet.dismiss() only when something moved, so the sheet stays open. |
| `a_failed_move_keeps_the_sheet_open_with_an_error_and_moves_nothing` | A failed move drops the pick or leaves the sheet busy, so the second try moves nothing. |
| `selected_folders_are_not_offered_as_targets` | FolderMoveController.open does not pass the selected folders as excludedFolderIds, or folderRows ignores them. |
| `moving_folders_changes_their_parent` | FolderViewModel.confirmMove does not pass the folder ids on, so selected folders stay where they are. |
| `the_folder_list_shows_a_new_subfolder_without_a_refresh` | FolderViewModel.listState reads the subfolders once instead of observing them. |
| `the_bookmark_list_follows_moves` | FolderViewModel.listState reads the bookmarks once instead of observing them. |
| `deleting_the_folder_on_screen_goes_back_to_its_parent` | The flow currentFolder no longer sets goneTo, or goes to Home instead of the parent, when the open folder is deleted. |
| `home_lists_its_subfolders_and_bookmarks_with_no_way_up` | The flow listState loads only after refreshScreen, so a folder that was just opened stays on its loading rows. |
| `a_nested_folder_carries_its_path_from_home_and_its_parent` | The flow listState builds the path from the last path shown plus this folder, so a folder opened directly loses the folders between. |
| `a_failed_read_shows_the_error_and_retry_loads_the_folder` | The catch on listState is removed, or retry() does not subscribe again. |
| `a_move_from_folders_can_be_undone` | FolderViewModel.undoMove does not pass the record on, or lastMove does not show the move. |

**22 other entries had a general reason**, such as "compared with its golden in CI", its speed, or a place in the slop catalog. I read each one again. `BookmarkFormScreenshotTest.editBookmarkDark` is now a delete. The other 21 stay, and the JSON file now gives each its own reason.

## Where I changed the readers' verdicts

The first reader marked 37 tests delete and 14 trim. The second reader agreed with 30 of the deletes and 12 of the trims.

- **Two of the 30 deletes became trims.** The 48 dp test of ShareSheetTest caught a real mistake. The sign-in test in BookmarkViewModelTest guards a rule that nothing else checks.
- **One delete that the second reader refused became a trim**, as that reader advised: `ShareSheetTest.the_longest_title_and_link_are_shown_whole`. The other four refused deletes are keeps.
- **Of the two unsure deletes, one is a keep and one a trim.** `NewBookmarkViewModelTest.startNew_at_home_reads_save_in_home` stays, but its check is not firm yet.
- **Two trims that the second reader refused are keeps**: `SelectionScopeTest.aCollectionSelectionStaysInItsEntry` and the benchmark `scrollRecents`.
- **Ten keeps became trims**: the four tests that wait 5 s, the short swipe test, two tests of FolderViewModelTest, and three tests with a half that cannot fail: `GoogleIdTokenSourceTest.anyOtherCredentialFails`, `RecentsScreenTest.theControlsAreNamedAndImagesAreNotDescribed` and `ShareViewModelTest.close_sends_the_final_bookmark_once_and_undo_sends_nothing`.
- **Five keeps became deletes**: `FolderViewModelTest.the_list_state_follows_a_new_subfolder`, `BookmarkFormScreenshotTest.editBookmarkDark`, `LoginScreenshotTest.loginDark`, `ShareSheetScreenshotTest.failedDark` and `FolderSheetControllerTest.a_folder_that_no_longer_exists_falls_back_to_home`. A fresh reader tried to prove the first two needed, together with the two trims of FolderViewModelTest, and could not. The last three came from the comparison of all entries: a reader found the cover and I checked it in the code.

## Why the counts differ

| Count | What it holds |
|---|---|
| 332 | Every test function that was read |
| 328 | Without 4 benchmark functions, which measure speed on a real phone. This list and its checker cover the 328. |
| 326 | Without 2 tests that need a device or a simulator. These run in the unit suite. |

The four benchmark functions all stay: `RecentsScrollBenchmark.scrollRecents`, `StartupBenchmark.startupNone`, `StartupBenchmark.startupPartial`, `BaselineProfileGenerator.generate`. The first holds 156 s of fixed waiting, but the second reader found that the waits have a purpose, and no change to them can be checked on this PC.
