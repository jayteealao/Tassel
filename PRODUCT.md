# Product

## Users
People who save and organize links on Android, one-handed and often interrupted: saving from another app's share sheet mid-browse, filing and finding later. They include TalkBack and large-font users, people who keep the system in dark mode (often at night, at low brightness), and tablet and foldable users who file in a wide window. Today the product has one active user with about 1,000+ bookmarks in 80 folders nested up to five levels deep.

## Product Purpose
Tassel is a filing cabinet for links. It saves a link from anywhere, files it into nested folders and smart collections, and finds it again. Success means the three core loops — save, find, organize — complete for every user, including TalkBack and dark-mode users, on phones and wide windows.

## Positioning
- **Filing, not reading.** A fast, quiet place to file links: nested folders and smart collections, with no reader, no feed and no social layer.
- **Offline-first, synced through your own account.** Bookmarks live on the device (Room) and sync through Firebase with a Google sign-in; nothing else to sign up for.
- **Share-sheet speed.** Saving from any app is one tap and done; the folder choice and undo come after the save, not before.

## Operating Context
Android phones (minSdk 24, targetSdk 36) and foldables/tablets in wide windows. Links arrive through the Android share sheet (`IntentActivity`, `SEND text/plain`, `VIEW http/https`) and through Add Bookmark. Bookmarks open in the browser; Tassel does not render pages. Sync goes to Firestore (`UserData/<uid>/Bookmarks`, `UserData/<uid>/Folders`).

## Capabilities and Constraints
- Native Android, Kotlin, Jetpack Compose, Material 3 (Compose BOM 2026.11.01 after the toolchain upgrade), Navigation 3, androidx.appstate, Room 3, Hilt, Firebase Auth (Credential Manager) and Firestore.
- No Material You / dynamic color.
- Device work goes through the Android CLI (project rule `android-cli-first`).
- Terms: a **bookmark** has a title (may be empty), a URL, a favicon, a description and a folder; a **folder** has a name and a parent (root is Home, id 1); **smart collections** are computed lists.
- Undecided: the wide-window layout form; a true-black theme option (later).

## Brand Commitments
- The name **Tassel**.
- The app icon (`app/src/main/res/drawable/tassel_app_icon.xml` and the launcher icon) stays as it is.
- The hard offset shadow and 2 dp border on cards stay.

## Evidence on Hand
- A Firestore export of the real account: 1,000 bookmarks (the first page of the collection) and 80 folders, at `.scratch/firebase-export/` (gitignored). The person allowed the design screens to use it as is (decision D-044).
- Real ranges from it: titles 0–317 characters (median 33, 30 empty); URLs up to 304 characters; folder names 1–27 characters; folder depth up to 5 (median 3); up to 564 bookmarks in one folder (median 5); 80% have a favicon; none have a thumbnail image.
- No testimonials, store listing, analytics or user research exist; future work must not invent them.

## Strategic Principles
- Saving never waits: save first, confirm and adjust after.
- Every loop works without sight, touch precision or light: accessibility and dark mode are part of done, not polish.
- Filing stays quiet: no feeds, no recommendations, no chrome that competes with the links.
- One system: every surface draws from the same tokens in light and dark.
