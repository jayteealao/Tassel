# Design Critique — Tassel

- **Date:** 2026-11-29
- **Scope:** freestanding critique of the whole app UI (`app/src/main/java/xyz/graphitenerd/tassel`), branch `feature/create-folder-flow`
- **Method:** sub-agent. A fresh-context reviewer judged the Compose code with no screenshots and without seeing the audit. The coordinator then checked C1, C3 and C4 against the code, and all three hold.
- **Design record:** no `PRODUCT.md`, `DESIGN.md`, `.ai/design/direction.md` or `02c-craft.md` exists. Identity was judged against what the code itself shows.
- **Design mode:** Operate on every surface: a tool, judged for earned familiarity.
- **Companion report:** [design-audit-2026-11-29.md](design-audit-2026-11-29.md) holds the measured checks (contrast, tokens, tap sizes).

Paths are relative to `app/src/main/java/xyz/graphitenerd/tassel/`. "Verify on device" marks an inference from code; check it with the Android CLI (`android screen capture`, `android layout`).

## Decisions taken after the critique

| Question | Answer |
|---|---|
| Which area is fixed first? | The folder sheet flows: C1, C2, C5, C12 |
| How much does the follow-up workflow cover? | Everything: all 17 critique issues and all 21 audit findings, sliced by move |
| Dark mode | Design a real dark variant of the monochrome tokens (white ink on near-black), not a light-only lock |

## Design specificity verdict

**Partly specific.** The code has a real, coherent look of its own:
- pure black on white, with 1 dp black hairline dividers between rows (`screens/recents/RecentsScreen.kt:240,301`, `screens/folders/FolderScreen.kt:298`);
- 24 dp pill buttons and outlined inputs;
- uppercase, heavy-weight folder names with 1.2 sp letter spacing (`ui/FolderCard.kt:87-91`);
- a tassel glyph as the brand mark (`ui/TopAppBar.kt:36`);
- a nav toggle whose selected tab becomes a solid black icon (`ui/ToggleViewButton.kt:84-98`).

It reads like a ledger or an index card, not stock Material.

These make it interchangeable with any bookmark manager:
- Behind the black and white, the theme is the untouched Android Studio template: Purple500/Purple700/Teal200 (`ui/theme/Color.kt:5-8`, `ui/theme/Theme.kt:9-18`), one overridden type style (`ui/theme/Type.kt:10-15`), and Material 1 `Card`, `Button` and `OutlinedTextField` defaults.
- Two icon libraries are mixed: FontAwesome for folder, link, font and history, and Material for everything else. The craft floor refuses this by default ("one library, one stroke").
- Red, green and gray status colors are off-palette: `Color.Red` (`ui/SwipeBox.kt:62`, `screens/create/AddBookmarkComponents.kt:252`), `Color.Green` (`ui/SwipeBox.kt:74`), and `Color.Gray`/`LightGray`.
- The empty state is a stock illustration with no words (`ui/EmptyFolder.kt:18`).

The character stops at the surface and does not reach how the app behaves.

## Heuristic score

| # | Heuristic | Score | Key issue |
|---|---|---|---|
| 1 | Visibility of system status | 2 | The share-sheet save gives no "saved" signal (`IntentActivity.kt:76-83`). Nested folders show no location, because the title is always "Tassels" (`ui/TopAppBar.kt:62`). "Folder created" and "Fetching title" are good. |
| 2 | Match with the real world | 2 | The sheet says "Move to folder" when you are creating a folder or choosing one for a new bookmark (`ui/FolderBottomSheet.kt:118`). "Choose folder" silently saves to Home. The brand icon is the add button. |
| 3 | User control and freedom | 2 | Delete has undo and back handlers exist. Search has no clear button and no exit (`ui/TopAppBar.kt:83-124`). Collections get stuck in selection mode (`screens/collections/SmartCollectionScreen.kt:114`). |
| 4 | Consistency and standards | 2 | Material 1 and 3 are mixed. There are two icon sets. The tab toggle swaps between icon-only and text-only. Search results drop the swipe and open behaviour that Recents has. |
| 5 | Error prevention | 2 | Undo on delete is good. Creating a folder on Add Bookmark does nothing (`screens/create/AddNewBookmarkScreen.kt:109`). No duplicate-folder-name check. Swipe delete fires above 0.95 progress with no hint. |
| 6 | Recognition rather than recall | 2 | Icon buttons have `contentDescription = ""`. The selected tab has no label. Long-press is the only way into selection, with no hint. |
| 7 | Flexibility and efficiency | 3 | Multiselect, select all, bulk move and delete, swipe delete, smart collections and search all exist. Search needs a submit tap. No sort or filter. |
| 8 | Aesthetic and minimalist design | 3 | The restrained monochrome is strong. The move sheet stacks create, back, rows with two targets each, and confirm. |
| 9 | Error recovery | 2 | "Couldn't fetch page info" is a gray caption with no retry (`screens/create/AddBookmarkComponents.kt:82-88`). The share sheet has no error state. |
| 10 | Help and documentation | 1 | Empty states are an image only. "About" is a TODO (`MainActivity.kt:65-67`). No first-run hints for long-press, swipe or collections. |
| **Total** | | **21/40** | **Acceptable (52%)** |

**Cognitive load: 3 of 8 checks fail, which is moderate.**
- 5-second test on Recents: you can't tell what the primary action is, because the add control is the app icon with an empty name.
- Failed checks:
  - Visual hierarchy: every row, divider and chip has the same weight.
  - Minimal choices: the move sheet shows more than four options.
  - Working memory: when saving, you have to remember which folder is "current".
- Decision points with more than four options: the move sheet (`ui/FolderBottomSheet.kt:99-299`) and the Recents header (menu, add, search, four chips).

## What's working

1. Every delete path (swipe, bulk, single) has an undo snackbar instead of a confirmation dialog, which is right for a tool (`screens/recents/RecentsScreen.kt:164-174`, `screens/folders/FolderScreen.kt:208-229`).
2. The monochrome hairline-and-pill style is consistent across the add, settings, login and sheet screens.
3. The add-bookmark form is well built:
   - it fetches the title and preview automatically and shows "Fetching title & preview…" while it waits;
   - it shows a preview card;
   - the save button stays visible and is disabled until there is a URL;
   - it shows a "Saving…" state (`screens/create/AddNewBookmarkScreen.kt:94-99`, `screens/create/AddBookmarkComponents.kt:235-278`).

## Issues, ordered by impact

| ID | Severity | Dimension | What | Where | Fix | Move | Status |
|---|---|---|---|---|---|---|---|
| C1 | high (P1) | heuristics 5, 9 | Creating a folder on Add Bookmark does nothing: `onCreateFolder = { }`. Typing a name and confirming clears the field, and no folder is created. | `screens/create/AddNewBookmarkScreen.kt:109`, `ui/FolderBottomSheet.kt:147-165` | Wire `onCreateFolder` to the real folder-creation path, with the parent set to the sheet's `currentFolder`. Auto-select the new folder, or hide the row where creating is unsupported. | implement; `harden` for the error path | fixed (57198ae, ebe5f33) |
| C2 | high (P1) | heuristics 2, 1; persona Casey | The create-folder sheet reuses the move sheet: the title says "Move to folder"; tapping a row does nothing; confirm reads "Select a folder" and is always disabled; navigating into subfolders has no effect, because the folder is created under the screen's current folder; and the unkeyed `remember` reads the open-expanded flag only once, so the sheet probably opens collapsed (verify on device). | `screens/folders/FolderScreen.kt:129-172`, `ui/FolderBottomSheet.kt:96,118`, `screens/folders/FolderViewModel.kt:389,400-403` | Give create mode its own setup: title "New folder", a "Create in: <parent>" line, the name field open and focused, a "Create" button, and no select targets. If sub-navigation stays, it should set the parent. Key the `remember` on `showCreateFolderExpanded`. | `clarify`, `layout`; the state bug goes to implement | fixed (977f45f, 125b3e5) |
| C3 | high (P1) | heuristics 4, 7; persona Alex | Search results can't be opened, swiped or selected: `BookmarkCard(bookmark = it)` has a no-op click. Search is submit-only, with no "no results" message and no clear button. | `ui/TopAppBar.kt:144-151`, `screens/recents/RecentsScreen.kt:155-162` | Pass the same click, long-press and `SwipeBox` as Recents. Add a clear (×) button and "No bookmarks match '…'". Consider results as you type. | `layout`, `clarify` | fixed (8090443, 4ffedb1) |
| C4 | high (P1) | heuristics 1, 9; personas Casey, Riley | The share-sheet save gives no confirmation. The loading card shows a hard-coded developer.android.com bookmark. The save starts right after the preview fetch without waiting for it. The dialog closes itself after 10 s. There is no failure state, no folder choice and no undo. | `IntentActivity.kt:76-88,141-147` | Use a neutral skeleton instead of fake data. Show "Saved to Home" with "Change folder" and "Undo". Show a retry on error. Make the timer wait for the save to finish. | `clarify`, `harden`; the race goes to implement | fixed (a620bb5, 2c7cc04, 1ae0553) |
| C5 | medium (P2) | heuristics 2, 1 | The folder row says "Choose folder" but saves to folder id 1 (Home) without saying so. It has no chevron. The sheet's confirm says "Move to …" for a choice. | `screens/create/AddBookmarkComponents.kt:128-160`, `screens/create/NewBookmarkViewModel.kt:114,161`, `ui/FolderBottomSheet.kt:289-292` | Default the row to "Home" (or the last used folder), label it "Save in", add a chevron, and give the sheet an `intent` (move, choose, create) that sets its title and button text. | `clarify` | fixed (977f45f, ebe5f33) |
| C6 | high (P1) | persona Sam; heuristic 6 | Menu, add, search and the selected tab have empty TalkBack names. "thumbnail" and "favicon" are read on every row. | `ui/TopAppBar.kt:55,71,103`, `ui/ToggleViewButton.kt:49-54,86-89`, `ui/BookmarkCard.kt:100,136` | Name them "Open menu", "Add bookmark" / "New folder", "Search", and "Recents, selected". Set decorative images to `null`. Add tab semantics to the toggle. | `harden` | fixed (ee65ad2, 18e1fe0, df2f91c) |
| C7 | high (P1) | heuristics 1, 3; personas Casey, Jordan | Nested folders show no location: the title is "Tassels" at every depth. Going up is only the system back. No breadcrumb and no counts. | `screens/folders/FolderScreen.kt:81-83,186-191`, `ui/TopAppBar.kt:60-65` | Title the bar with the current folder name, show a back arrow when there is a parent, and add a one-line path. Add an empty-folder message with an action. | `layout`, `clarify` | fixed (571b998, c78f250) |
| C8 | medium (P2) | heuristic 10; persona Riley | Empty states are a picture with no words. An empty Recents screen hides search and collections. `EMPTY` is the default state before data arrives, so it probably flashes on a cold start (verify on device). The Folders screen has no empty state. | `screens/recents/RecentsScreen.kt:213`, `ui/EmptyFolder.kt:18-22`, `screens/recents/BookmarkViewModel.kt:47`, `screens/folders/FolderScreen.kt:231-304`, `screens/collections/SmartCollectionScreen.kt:93-96` | Write an empty state per screen: one line of text and one action. Keep the app bar and search visible. Use a loading skeleton for the first load. | `onboard`, `clarify` | fixed (ec03beb, 46ea8eb, 47ac89b, 571b998) |
| C9 | medium (P2) | heuristics 3, 4 | Long-press in a smart collection enters selection mode with no `SelectionTopBar`, so there is no way out. The selection state leaks into Recents. | `screens/collections/SmartCollectionScreen.kt:114` | Show the `SelectionTopBar` there with the same actions, or turn long-press off. Scope the selection state to the screen. | `layout`, `polish` | fixed (9996419, e899a5b) |
| C10 | medium (P2) | heuristics 5, 4 | The swipe threshold is `width / 0.75`, which is 133% of the row. Delete fires from a `progress > 0.95` check run during composition. The swipe background has no label. Edit swipe is off and `onEdit = {}`, so the edit screen exists but nothing opens it. | `ui/SwipeBox.kt:51-91`, `screens/TasselNavHost.kt:73-88` | Use a threshold of about 40% of the row, add a visible "Delete" label, and delete from the swipe's confirm callback instead of the composition check. Give each bookmark a path to edit. | `adapt`, `harden`; the edit entry goes to implement | fixed (debc240, 35ff224) |
| C11 | medium (P2) | heuristics 4, 8 | The bottom nav draws over sheets and their dimmed background. That is covered over with `Spacer(100.dp)` and a 96 dp snackbar gap. The nav background is 50%-alpha white. The selected tab is icon-only and the other tab is text-only. | `MainActivity.kt:81-108`, `ui/FolderBottomSheet.kt:298`, `screens/recents/RecentsScreen.kt:149`, `screens/folders/FolderScreen.kt:202`, `ui/ToggleViewButton.kt:84-98` | Hide the nav while a sheet or selection mode is open, or move it into the Scaffold `bottomBar` slot. Give both tabs an icon and a label. Use a solid background. | `layout`, `polish` | fixed (df2f91c, 33727c1) |
| C12 | medium (P2) | personas Casey, Sam; heuristic 6 | Each sheet row has two tap targets, and the chevron is 32 dp. The sheet column doesn't scroll, so with the keyboard open or large text the confirm button can go off-screen (verify with `android layout` at font scale 1.5). The "Back" row uses a right-pointing arrow. Names aren't truncated. | `ui/FolderBottomSheet.kt:99-299,221-233,242,289-292,313-359` | Give the chevron a 48 dp hit area, make the sheet scroll or add `imePadding()`, use a left-pointing arrow, and set `maxLines = 1` with an ellipsis. | `harden` | fixed (3738d26, ff89020) |
| C13 | medium (P2) | heuristics 2, 4 | "Sign in with Google" and "Sign in with Email" both call the same `onSignIn`. The consent line names Firebase, not what is synced. "About" is an empty TODO. "Version" appears twice. | `screens/login/LoginScreen.kt:154-200`, `MainActivity.kt:65-67`, `ui/NavDrawer.kt:79-97`, `screens/settings/SettingsScreen.kt:106-112` | Use one "Continue" sign-in, or set up each provider separately. Hide "About" until it exists. Say what syncs: "Your bookmarks and folders, across your devices". | `clarify`, `simplify` | fixed (0e2c56f, e582a3a) |
| C14 | medium (P2) | identity, specificity | The theme contradicts the monochrome look: purple and teal are declared but unused, and every screen hard-codes black and white. The system bars are always white. Dark mode picks a dark palette under white screens, which gives a half-dark mix. Only one type style is defined. | `ui/theme/Theme.kt:9-36`, `MainActivity.kt:49-54`, `ui/theme/Type.kt:10-15` | Write a short direction first: who it's for, a type pairing, a restrained accent. Turn black, white, gray and the hairline into theme tokens. **Decision: design a real dark variant.** | design directions, then `colorize` | fixed (2a63592, 0e27eb6, c698807) |
| C15 | low (P3) | heuristic 8; persona Riley | Folder names are uppercase with no `maxLines`, so long names wrap without limit. A bookmark with no title leaves an empty title slot. The URL line is LightGray at 12 sp. The chips are 40/44 dp tall. | `ui/FolderCard.kt:86-92`, `ui/BookmarkCard.kt:120-152`, `ui/SmartCollectionCard.kt:41,91` | Clamp folder names to 2 lines with an ellipsis, fall back to the host name when there's no title, use a darker secondary tone, and give chips a 48 dp minimum. | `harden`, `polish` | fixed (18e1fe0, 307d4df, 1ea3c0c) |
| C16 | low (P3) | heuristic 4 | The drawer opens only from the icon (`gesturesEnabled = drawerState.isOpen`) and holds only Settings and About. Add uses the brand icon on Recents but a new-folder icon on Folders. Selection mode is long-press only, with no hint. | `MainActivity.kt:59`, `screens/recents/RecentsScreen.kt:140-143`, `screens/folders/FolderScreen.kt:187` | Use a plus icon for add, keep the brand mark in the title, rethink where Settings lives, and add a one-time hint for long-press. | `adapt`, `onboard` | dropped (D-416) |
| C17 | nit | heuristic 8 | `Log.d` inside composition, commented-out dead code, and preview leftovers (`Greeting2`, unused `newBookmarkCard.kt`, the empty `BookmarkCardOptions`). | `ui/SwipeBox.kt:86`, `screens/recents/RecentsScreen.kt:201-207`, `IntentActivity.kt:177-188`, `ui/BookmarkCard.kt:160-164` | Remove them. | housekeeping | fixed (5226790, eb4389a, db1ad69, 4466c06, 18e1fe0) |

Status: fixed (<commit>) or dropped (<decision>), checked against the code on 2026-11-30.

Severity: blocker 0 · high 6 · medium 8 · low 2 · nit 1 (17 issues)

## Persona red flags

The reviewer walked Alex and Sam (a data-heavy list view), Casey (a form on a phone, used one-handed and often interrupted) and Riley (worst-case states). Jordan was left out because the app has no onboarding to walk.

- **Alex, the impatient expert:**
  - The fastest way to find and open a bookmark ends in a dead tap (C3).
  - There is no live search, no sort and no keyboard path.
  - Bulk move is hidden behind a long-press with no hint, and the move sheet needs two taps per level (C12).
- **Sam, who uses TalkBack:**
  - Menu, add, search and the selected tab have no names (C6).
  - Every row reads "thumbnail" and "favicon".
  - Selection is shown by an outline and a checkbox with no spoken state.
  - The only per-row delete is a swipe with no accessible action (C10).
- **Casey, the distracted phone user:**
  - The main actions sit at the top of a tall screen.
  - The sheet's confirm button sits behind the bottom nav (C11).
  - The share-sheet save gives no confirmation and closes after 10 s (C4).
  - An interruption on Add Bookmark loses the folder choice, because `selectedFolder` is local state (`screens/create/AddNewBookmarkScreen.kt:62-63`).
- **Riley, the stress tester:**
  - A Recents screen with no bookmarks flashes the empty picture and hides search (C8).
  - A 40-character folder name wraps without limit, and "Move to <name>" has no ellipsis.
  - A bookmark with no title leaves an empty slot.
  - A failed fetch shows gray text with no retry.
  - Rotating mid-create loses the typed name (`ui/FolderBottomSheet.kt:97`).
  - At large text sizes the confirm button goes off-screen (C12).

## Summary assessment

The black-on-white hairline direction is a real point of view, and the core loops work: add, delete with undo, and multiselect move. The create-folder and move flow on this branch is the weakest part: one sheet does three jobs and fails two of them (C1, C2, C5). Fix those first. Then make search results open (C3), make the share-sheet save trustworthy (C4), and give screens a location and words (C6, C7, C8). After that, write down a design direction so the theme matches the product (C14).

## Overlap with the audit

The two reports name the same problem in these places, so fix each pair once:
- C6 = audit A4 and I4 (accessible names)
- C10 = audit A9 and P2 (swipe)
- C11 = audit A11 (bottom nav background)
- C12 = audit A6 (chevron tap size)
- C14 = audit A1, A5, T1, T2 (theme and dark mode)
- C15 = audit A2 and A7 (URL contrast, chip height)
