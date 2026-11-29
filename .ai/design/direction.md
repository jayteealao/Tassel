---
schema: sdlc/v1
type: design-direction
updated-at: "2026-11-29T13:40:00Z"
confirmed-by: record
---

## Goals
- One designed monochrome system (restrained mono + one accent) in light and a soft dark — so dark mode is usable and the identity holds at night (design-fixes-dark-theme, D-024, D-026).
- Every core loop (save, find, organize) completes for TalkBack, large-font and dark-mode users — the audit scored accessibility 1/4.
- Save first, adjust after: the share sheet confirms and allows undo — so saving never waits.
- Layouts adapt to wide windows — tablets and foldables (D-019).

## Future direction
- **True-black theme** — an OLED option beside the soft dark; starts when the soft dark ships.
- **Tags and filters** — organizing beyond folders; starts when folder depth or counts outgrow browsing.
- **Reading / preview pane** — a link preview inside the app, especially on wide windows.
- **Widgets / quick settings** — save or open recents from the home screen.

## Open decisions

## Decided
- Wide windows: two panes; navigation is the bottom bar by default or the Material rail by a setting — 2026-11-29, design-fixes-dark-theme (D-046, D-051).
- Build off the current app: white ground, 1 dp ink rules, flat rows, no hue, the current bottom bar — 2026-11-29, design-fixes-dark-theme (D-045, D-052).
- No Material You / dynamic color — 2026-11-29, design-fixes-dark-theme: "Never material you".
- Keep the name, the app icon, and the offset shadow + 2 dp border — 2026-11-29, design-fixes-dark-theme (D-041).
