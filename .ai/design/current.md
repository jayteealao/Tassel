---
schema: sdlc/v1
type: design-current
updated-at: "2026-11-29T13:40:00Z"
design-system: "none"
---

## Surfaces
Paths are relative to `app/src/main/java/xyz/graphitenerd/tassel/`.

| Surface | Path | Last changed by (slug) | Screen | Drift from the system |
|---|---|---|---|---|
| Recents | `screens/recents/RecentsScreen.kt` | — | recents | Hard-coded black/white; M2; no dark |
| Folders | `screens/folders/FolderScreen.kt` | — | folders | No location/breadcrumb; M2 |
| Folder sheet | `ui/FolderBottomSheet.kt` | — | folder-sheet | One sheet, move copy for every mode; 32 dp chevron; no scroll |
| Add / Edit bookmark | `screens/create/AddNewBookmarkScreen.kt`, `screens/create/AddBookmarkComponents.kt` | — | add-bookmark, edit-bookmark | Create folder no-op; silent Home default; FontAwesome icons |
| Share sheet | `IntentActivity.kt` | — | share-sheet | Silent save; fake loading bookmark; shimmer; 10 s close |
| Search | `ui/TopAppBar.kt` (SearchContent) | — | search | Results not clickable; submit-only |
| Smart collection | `screens/collections/SmartCollectionScreen.kt`, `ui/SmartCollectionCard.kt`, `ui/SmartCollectionsSection.kt` | — | smart-collection | M3 with no M3 theme; no selection bar |
| Settings | `screens/settings/SettingsScreen.kt` | — | settings | White background hard-coded; no appearance |
| Login | `screens/login/LoginScreen.kt` | — | login | Two buttons, one action; FirebaseUI XML theme |
| Nav drawer | `ui/NavDrawer.kt` | — | nav-drawer | Icon-only open |
| Bottom nav | `MainActivity.kt` | — | — | 50% white over content; icon-only selected tab |
| Bookmark row | `ui/BookmarkCard.kt`, `ui/SwipeBox.kt` | — | — | LightGray URL; swipe threshold bug |
| Folder row | `ui/FolderCard.kt` | — | — | Uppercase names, no maxLines |
| Empty state | `ui/EmptyFolder.kt` | — | — | Picture with no words |

## System in code
- Theme: `ui/theme/Theme.kt`, `Color.kt`, `Shape.kt`, `Type.kt` — the Android Studio Material 2 purple/teal template, unused by the screens.
- About 170 hard-coded colours across 20 files (audit T1); radii 4/8/16/20/22/24 dp and 50% (audit I2).
- Cards: black 2 dp border with a hard offset shadow (`ui/BookmarkShape.kt`).

## Design debt
- Every finding of `docs/design-audit-2026-11-29.md` (A1–A11, P1–P4, T1–T2, I1–I4) and `docs/design-critique-2026-11-29.md` (C1–C17) — created before workflows; paying slug: design-fixes-dark-theme (open).
