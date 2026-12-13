# Design

## Overview
Tassel is a calm, precise, tactile filing tool: a well-kept card index. Ink on paper by day, soft ink-on-charcoal by night. Operate density: lists that scan fast, controls that stay out of the way, hierarchy carried by weight and size rather than colour. The hard offset shadow and 2 dp border on cards are a kept signature. Rejected: stock Material purple and generated tonal palettes, image-led grids, glassy gradients and blur, news-reader chrome, Material You.

Token file: app/src/main/java/xyz/graphitenerd/tassel/ui/theme/DesignTokens.kt

## Colors
Monochrome, built off the current app: black ink on a white ground, with 1 dp ink rules between rows (white, not grey, as the current app). The "accent" is the ink itself: a solid ink fill marks the one primary action, the current tab and a selected item, exactly as the current bottom bar's selected button does (no blue: the one hue is red, for errors). Red is kept for error only. Light is card stock by day; dark is a soft charcoal composed on its own (not inverted, not #000), where the ink turns to a light chalk and the fills invert. No dynamic color.

### Token roles
| Role | Token | Light (light) | Dark (dark) | Used for |
|---|---|---|---|---|
| ground | | #FFFFFF | #161615 | page background: white, as the current app |
| surface | | #FFFFFF | #161615 | rows, the top bar and fields (one plane with the ground) |
| surface-raised | | #FFFFFF | #222220 | sheets, menus and dialogs |
| surface-sunken | | #F2F2F0 | #262624 | pressed and hovered rows, disabled fills and loading placeholders |
| text | | #141414 | #ECECE7 | body text, titles and icons |
| text-secondary | | #5E5E5A | #A9A9A2 | URLs, counts and metadata |
| text-on-accent | | #FFFFFF | #161615 | text and icons on the accent |
| accent | | #141414 | #ECECE7 | primary action, current tab, selection (ink fill) |
| accent-soft | | #F2F2F0 | #2C2C29 | the ground of a selected row |
| border | | #141414 | #8C8C85 | card borders and control outlines |
| hairline | | #141414 | #4E4E49 | the 1 dp ink rule under rows and bars, as the current app |
| focus | | #141414 | #ECECE7 | focus ring |
| error | | #B3261E | #FF8A80 | state color: error |
| warning | | #8A5300 | #F2C14E | reserved; not used: the app shows no warning state |
| success | | #2E6B34 | #86CF8F | reserved; not used: a success is said in ink with a check icon |
| info | | #0B6385 | #7CC4E4 | reserved; not used: an info notice is drawn in ink |
| scrim | | #14141466 | #00000099 | the dim behind sheets and dialogs |

## Typography
One family: Roboto, the system face (`FontFamily.Default`), on a fixed Operate scale of ratio 1.2 from a 16 sp body. Hierarchy by weight and size together: titles Medium 500, folder names Black 900 in capitals as the current app draws them, metadata Regular 400 in text-secondary. Body measure on wide windows stops at about 70 characters. Text sizes are sp and follow the font scale.

### Token roles
| Role | Token | Value | Used for |
|---|---|---|---|
| font-body | | Roboto, system-ui, sans-serif | body text, labels and data |
| font-display | | Roboto, system-ui, sans-serif | screen and section titles |
| font-mono | | monospace | not used in the UI; reserved |
| text-xs | | 12px | captions and badges |
| text-sm | | 14px | metadata, URLs and secondary labels |
| text-md | | 16px | body, row titles and controls |
| text-lg | | 19px | section and sheet titles |
| text-xl | | 23px | screen titles |
| weight-regular | | 400 | body and metadata |
| weight-medium | | 500 | row titles and buttons |
| weight-bold | | 700 | screen titles and labels |
| weight-black | | 900 | folder names in capitals (as the current app), the site letter of a row tile, the matched words of a search |
| leading-tight | | 1.25 | titles |
| leading-body | | 1.45 | body and rows |

## Layout
A single column on phones with the current app's 20 dp gutter; lists are flat rows on white with a 1 dp ink rule under each, never cards. A 4-unit spacing base. Wide windows (from 600 dp) change the layout form chosen at the design stage; the body measure stays capped.

### Token roles
| Role | Token | Value | Used for |
|---|---|---|---|
| space-1 | | 4px | icon-to-label gaps |
| space-2 | | 8px | within a row |
| space-3 | | 12px | row padding |
| space-4 | | 16px | screen gutter, card padding |
| space-5 | | 24px | between groups |
| space-6 | | 32px | between sections, empty-state spacing |
| gutter | | 20px | the screen gutter of the current app (20 dp) |
| size-target | | 48px | the smallest touch target |
| size-control | | 48px | the height of buttons, fields and rows |
| size-icon | | 24px | an icon |
| size-favicon | | 20px | a favicon in a row |
| measure | | 70ch | the longest line of text |

## Elevation & Depth
The kept signature is the index card: a 2 px border with a hard offset shadow, no blur. In dark the offset is a lighter graphite block, because a black shadow disappears on charcoal; raised layers also get a lighter surface. Sheets and menus use a soft overlay shadow plus the scrim.

### Token roles
| Role | Token | Light (light) | Dark (dark) | Used for |
|---|---|---|---|---|
| shadow-raised | | 3px 3px 0 0 #141414 | 3px 3px 0 0 #4A4A45 | the hard offset of the bottom bar buttons and the primary button |
| shadow-pressed | | 1px 1px 0 0 #141414 | 1px 1px 0 0 #4A4A45 | a raised button or bar button while pressed |
| shadow-overlay | | 0 8px 24px 0 #14141429 | 0 8px 24px 0 #00000066 | menus, sheets and dialogs |

## Shapes
Small, consistent radii: the card is a card, not a pill. Pills only for chips and the search field.

### Token roles
| Role | Token | Value | Used for |
|---|---|---|---|
| radius-sm | | 8px | buttons, fields and the nav buttons |
| radius-md | | 8px | cards and panels (the current folder card) |
| radius-lg | | 16px | the top corners of sheets, dialogs |
| radius-full | | 999px | chips, the search field and avatars |
| border-width | | 2px | card and control borders |
| hairline-width | | 1px | dividers |

## Motion
Motion only conveys state: a sheet rising, a row settling after a swipe, a snackbar, the selection change. No bounce. Everything respects "Remove animations".

### Token roles
| Role | Token | Value | Used for |
|---|---|---|---|
| duration-fast | | 100ms | press feedback and toggles |
| duration-base | | 250ms | sheets, snackbars and row settling |
| duration-slow | | 400ms | screen transitions |
| ease-standard | | cubic-bezier(0.2, 0, 0, 1) | most movement |
| ease-exit | | cubic-bezier(0.3, 0, 1, 1) | leaving the screen |

## Components
The library lives in `.ai/design/components/` (one specimen page per component, every variant and state, light and dark); `components.css` styles it from tokens only.

- **Frames:** app-frame (compact: top bar + body + bottom nav bar; expanded: nav rail + main), sheet, nav-drawer.
- **Navigation:** top-bar (home, nested, form, selection), nav-bar (bar, rail; labelled tabs), breadcrumb (the folder path).
- **Rows:** bookmark-row (browse, select, selected; the current app's row: a tile at the start, a two-line title, the host in text-secondary, an ink rule under it; edit and delete by swipe only), folder-row (flat, the folder glyph and the name in heavy capitals over an ink rule, as the current app; a radio row in the sheet), swipe-reveal (edit is the accent, delete is error), list-item, skeleton-row.
- **Controls:** button (filled for the one primary action, outlined, text), icon-button (48 dp), search-field, chip (smart collections, with a count), checkbox, text-field, folder-field ("Save in"), segmented (Appearance).
- **Feedback:** snackbar (with Undo), notice (info in ink, error in red), empty-state (always words and an action), share-card (saved, failed).

## Do's and Don'ts
- Do keep the hard offset shadow and 2 dp border on the bottom bar buttons and the primary button; lists are never cards.
- Do start from the current app and evolve it: a white ground, the 20 dp gutter, 1 dp ink rules, no section labels that repeat the screen title, no row buttons where a swipe already does the job.
- Don't use dynamic color (Material You).
- Don't use stock Material baseline colours or a generated tonal surface ladder.
- Don't use colour as decoration: ink fill marks the primary action, the current tab and selection; red marks errors only. No blue or other hue.
- Do keep the bottom bar of the current app: two bordered buttons with the offset shadow, the current one filled with ink and labelled. On wide windows the bar floats at the foot of the list pane, or, by a setting, the standard Material rail replaces it.
