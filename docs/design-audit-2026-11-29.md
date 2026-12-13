# Design Audit Report — Tassel

- **Date:** 2026-11-29
- **Scope:** freestanding audit of the whole app UI (`app/src/main/java/xyz/graphitenerd/tassel`), branch `feature/create-folder-flow`
- **Method:** read the code only. No verify had run and no `DESIGN.md` exists. Contrast was calculated from the hex values in the code. No emulator was started, so the dark-mode findings come from how Compose picks text colors and have not been seen on a screen.
- **Design mode:** operate (bookmarks, folders, collections, settings)
- **Verdict:** **fail** (a blocker finding exists)

**Overall score**: 9/20

| Dimension | Score | Summary |
|---|---|---|
| Accessibility | 1/4 | Gray text everywhere fails contrast (3.5:1 and 1.6:1). The top-bar and search icon buttons have empty names. |
| Performance | 3/4 | Lists use keys and paged data. `SwipeBox` writes its width state during composition and logs every swipe frame. Thumbnails load larger than they show. |
| Theming | 1/4 | About 170 hard-coded colors. The theme is the unused purple Material 2 template. Dark mode is broken. |
| Responsive | 2/4 | Works on a phone. Several taps are under 48 dp, fixed heights clip large text, and no layout adapts to wider screens. |
| Implementation integrity | 2/4 | Material 2 and Material 3 are mixed, there is no design system, and radii vary (4/8/16/20/22/24 dp and 50%). The black-and-white bordered look is consistent, though. |

Severity: blocker 1 · high 6 · medium 9 · low 5 (21 findings)

## Critical issues

- **Dark mode makes content unreadable.** `TasselTheme` switches to `darkColors` when the system is dark (`ui/theme/Theme.kt:33`). But the surfaces force `Color.White`: `ui/BookmarkCard.kt:63,73`, `ui/FolderBottomSheet.kt:68`, `ui/TopAppBar.kt:42` and others. Text with no color of its own then defaults to white, like the bookmark title at `ui/BookmarkCard.kt:121`, so it is white on white.
- **Status bar in dark mode.** `MainActivity.kt:50` paints the bar white and turns dark icons off when the system is dark. The result is white icons on a white bar.
- **Contrast fails across the app.** `Color.Gray` (#888) on white is 3.5:1 against the 4.5:1 minimum. `Color.LightGray` (#CCC) on white is 1.6:1, which is used for the bookmark URL at `ui/BookmarkCard.kt:149`.

## Findings

Paths are relative to `app/src/main/java/xyz/graphitenerd/tassel/`.

| ID | Severity | Rule | Where | Observation | Recommendation | Status |
|---|---|---|---|---|---|---|
| A1 | blocker | Floor 11, theme switch | `ui/theme/Theme.kt:33`, `ui/BookmarkCard.kt:63-121`, all screens | Dark palette applied under hard-coded white surfaces, so text has no contrast | Lock the app to light for now, or replace each `Color.White`/`Black` with `MaterialTheme.colors.surface`/`onSurface` — move: `colorize` | fixed (0e27eb6, ed99006, 51a76f3) |
| A2 | high | Floor 1 | `ui/BookmarkCard.kt:149` | Bookmark URL #CCC on white: 1.6:1 at 12 sp | Use a secondary-text token ≥4.5:1 (for example #595959 or darker) — move: `colorize` | fixed (18e1fe0, ed99006) |
| A3 | high | Floor 1 | `ui/FolderBottomSheet.kt:231,265`, `ui/SmartCollectionCard.kt:71,121`, `screens/settings/SettingsScreen.kt:122,164`, `ui/NavDrawer.kt:95`, `screens/login/LoginScreen.kt:123,197,212,227`, `screens/create/AddBookmarkComponents.kt:80,87,208,227` | `Color.Gray` text at 3.5:1 | Same token as A2 — move: `colorize` | fixed (e970e02, ed99006, 51a76f3) |
| A4 | high | Names | `ui/TopAppBar.kt:55,71,103` | Menu, app-icon and search `IconButton`s have `contentDescription = ""`; TalkBack reads nothing | "Open menu", "Add bookmark" (or the real action), "Search" — move: `harden` | fixed (1ef47b7, ee65ad2, d31a565) |
| A5 | high | Status bar | `MainActivity.kt:50` | Status bar white with light icons in dark mode | Follow the surface token; move off deprecated Accompanist to `enableEdgeToEdge` — move: `colorize` | fixed (c698807) |
| A6 | medium | Floor 5 | `ui/FolderBottomSheet.kt:352` | "Enter folder" `IconButton` forced to 32 dp, beside the row's own tap target | Keep 48 dp (drop `.size(32.dp)`) — move: `harden` | fixed (3738d26, ff89020) |
| A7 | medium | Floor 5, 22 | `ui/SmartCollectionCard.kt:41,91` | Collection chips 44/40 dp tall at fixed height; 13 sp text clips at large font scale | `heightIn(min = 48.dp)` — move: `harden` | fixed (307d4df) |
| A8 | medium | Semantics | `ui/FolderBottomSheet.kt:312`, `ui/BookmarkCard.kt:64` | Selectable rows use plain `clickable`; the selected state isn't announced | `Modifier.selectable(selected, role = Role.RadioButton/Checkbox)` — move: `harden` | fixed (3738d26, 18e1fe0) |
| A9 | medium | Semantics | `ui/SwipeBox.kt:108` | Swipe-to-delete has no accessibility action (deleting is still possible through multiselect) | Add `semantics { customActions = listOf(Delete) }` — move: `harden` | fixed (bdd297f) |
| A10 | medium | Floor 22 | `MainActivity.kt:101`, `ui/FolderBottomSheet.kt:260,279` | Fixed `height()` on containers with text | Use `heightIn(min=…)` — move: `harden` | fixed (ff89020, 33727c1) |
| A11 | medium | Floor 3 | `MainActivity.kt:99` | Bottom nav sits on 50%-alpha white over scrolling content, so the nav's contrast depends on the content behind it | Use an opaque surface token, or blur the backdrop per platform — move: `colorize` | fixed (df2f91c) |
| P1 | medium | Perf: state in composition | `ui/SwipeBox.kt:126-130` | `width = maxWidth` writes state during composition for every list item, causing extra recompositions | Read size with `onSizeChanged`, or drop it (see P2) | fixed (debc240) |
| P2 | medium | Behaviour | `ui/SwipeBox.kt:55` | Threshold `width / 0.75` is 133% of the width, though the comment says 75%. Only a fling can dismiss | `width.toPx() * 0.75f` — move: `harden` | fixed (debc240) |
| P3 | low | Perf | `ui/SwipeBox.kt:86,109` | `Log.d` on every swipe frame, and `animateContentSize` on every row | Remove the log; scope the animation | fixed (debc240, eb4389a) |
| P4 | low | Media | `ui/BookmarkCard.kt:95` | Thumbnail fetched at 600 px for a 72 dp box (~216 px at 3×) | Let Coil size from layout | fixed (b7b8211) |
| T1 | high | Floor 11 | ~170 sites across 20 files | Colors hard-coded instead of taken from the theme. `Color.Green` selection (`ui/FolderDropDownMenu.kt:145`) and `Color.Red` shadow (`ui/TagButton.kt:69`) are off-palette | Define a monochrome token set (ground, ink, ink-secondary, hairline, accent, error) in `Theme.kt` — move: `colorize` | fixed (51a76f3, 51fd1b2) |
| T2 | medium | Tokens | `ui/theme/Color.kt`, `ui/theme/Theme.kt` | Theme is the Android Studio purple/teal template, which no screen uses | Replace it with the real palette from T1 — move: `colorize` | fixed (2a63592, 0e27eb6) |
| I1 | medium | Integrity | 28 M2 vs 4 M3 imports; `ui/SwipeBox.kt:68` | M3 `colorScheme` read with no M3 `MaterialTheme` provided, so it always gets the default light scheme | Pick one Material version, or provide both themes from the same tokens — no move (plan a migration) | fixed (0e27eb6, 8599545, f9f6e10, 30cdc9e) |
| I2 | low | Polish | `ui/theme/Shape.kt`, chips 20/22 dp, button 24 dp, search 50%, selected border 8 dp, drop-down 16 dp | Radii picked by habit, not from tokens; pill shapes by default | Define 2–3 shape tokens — move: `polish` | fixed (95395ba) |
| I3 | low | Model tell | `ui/TagButton.kt:48` | `DampingRatioHighBouncy` spring on an Operate surface (only used in a preview today) | Delete `TB2`, or use a no-bounce spec — move: `animate` | fixed (5226790) |
| I4 | low | Names | `ui/SmartCollectionCard.kt:55`, `ui/BookmarkCard.kt:100,136` | Icon and image descriptions repeat the title or say "thumbnail", so TalkBack reads them twice | Set decorative images to `contentDescription = null` — move: `harden` | fixed (18e1fe0, 307d4df) |

Status: fixed (<commit>) or dropped (<decision>), checked against the code on 2026-11-30.

**Not counted as findings:** Hard offset shadows and 2 dp black borders aren't faults here, because the app has a consistent monochrome, neobrutalist look. The 24 dp `SelectionCheckbox` is fine because the whole card is the tap target. The swipe background icon correctly uses `contentDescription = null`.

## Recommended fixes, by impact

1. **`colorize`** (A1, A2, A3, A5, A11, T1, T2). Add a small token set to `TasselTheme` and replace the hard-coded colors. Until that's done, lock the app to light theme to remove the blocker cheaply.
2. **`harden`** (A4, A6–A10, P2, I4): add accessible names, 48 dp tap targets, selection semantics, minimum heights instead of fixed ones, and fix the swipe threshold.
3. **Performance cleanup** (P1, P3, P4): all inside `SwipeBox` and `BookmarkCard`.
4. **`polish` / `animate`** (I2, I3), plus a decision about the Material 2/3 mix (I1).

## To confirm on a device

The dark-mode findings (A1, A5) are inferred from the code. Confirm them with the Android CLI: switch the emulator to dark mode, then capture the Recents screen and the folder bottom sheet with `android screen capture`.
