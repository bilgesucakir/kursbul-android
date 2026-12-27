# Design 3.0 (palette "Arena") in the Android app

Owner decision 2026-12-18; the web app has it since 2026-12-20. Source of truth: `kursbul-vue-ui/design-proposals/DESIGN-3.0.md` and the
`--d3-*` tokens in `kursbul-vue-ui/src/styles/tokens.css`. This file is the one place where the Android names are mapped to the web tokens.
Never write a colour, a corner or a size into a screen: take it from `ui/theme/` (`KursbulTheme.colors`, `KursbulShapes`, `KursbulSpacing`, `KursbulType`).

Files: `ui/theme/Color.kt`, `Shape.kt`, `Spacing.kt`, `Type.kt`, `Theme.kt`; shared pieces in `ui/components/D3Components.kt`, `PageFrame.kt`,
`AuthComponents.kt` (`AuthFrame`), `FormComponents.kt` (buttons, fields).

## Colours

The old Grafit names are kept and carry the Design 3.0 values, so every screen follows the theme. The action blue and the band are the same in both themes.

| Compose (`KursbulTheme.colors.`) | Web token | Light | Dark |
|---|---|---|---|
| `bg` | `--d3-page` | `#EEF2F7` | `#07111F` |
| `surface` | `--d3-surface` | `#FFFFFF` | `#0F1C30` |
| `raised` | `--d3-raised` | `#FFFFFF` | `#162640` |
| `field`, `sunk` | `--d3-field` | `#E6EBF2` | `#1A2A42` |
| `fieldHover` | `--d3-field-hover` | `#DAE1EB` | `#243857` |
| `ink` | `--d3-ink` | `#0D1726` | `#EEF3FA` |
| `muted` | `--d3-muted` | `#46536A` | `#A9B6C8` |
| `faint` | `--d3-faint` | `#66728A` | `#8494AA` |
| `primary` | `--d3-action` | `#0067E6` | `#0067E6` |
| `primaryHover` | `--d3-action-hover` | `#0056C2` | `#0056C2` |
| `onPrimary` | `--d3-on-action` | `#FFFFFF` | `#FFFFFF` |
| `primaryText` | `--d3-link` | `#0060D6` | `#5AA6FF` |
| `primarySoft` / `primarySoftHover` | `--d3-action-soft` / `-hover` | `rgb(0 103 230 / .10)` / `.17` | `rgb(90 166 255 / .14)` / `.22` |
| `error` | `--d3-error-text` | `#B3202C` | `#FF8C8C` |
| `success` | `--d3-ok-text` | `#12764A` | `#2EE88F` |
| `saved` | `--d3-saved` | `#D92D3A` | `#FF5A5A` |
| `backdrop` | `--d3-scrim` | `rgb(0 18 45 / .55)` | `rgb(0 18 45 / .55)` |
| `band` | `--d3-band` | `#002A5E` | `#002A5E` |
| `band2` | `--d3-band-2` | `#0A3772` | `#0A3772` |
| `onBand` | `--d3-on-band` | `#FFFFFF` | `#FFFFFF` |
| `onBandSoft` | `--d3-on-band-soft` | `rgb(255 255 255 / .85)` | same |
| `glass` / `glassStrong` | `--d3-glass` / `--d3-glass-strong` | `rgb(255 255 255 / .10)` / `.14` | same |
| `typeSports` | `--d3-type-sports` | `#2EE88F` | `#2EE88F` |
| `typeArt` (also `danger`) | `--d3-type-art` | `#FF5A5A` | `#FF5A5A` |
| `typeMusic` (also `focusOnBand`) | `--d3-type-music` | `#FFDD00` | `#FFDD00` |
| `typeCrafts` | `--d3-type-crafts` | `#FF9F1C` | `#FF9F1C` |
| `typeEducation` | `--d3-type-education` | `#5AB8FF` | `#5AB8FF` |
| `onType` (also `onDanger`) | `--d3-on-type` | `#001A3D` | `#001A3D` |
| `fieldLight`, `inkLight`, `faintLight` | `--d3-field-light`, `--d3-ink-light`, `--d3-faint-light` | `#FFFFFF`, `#0D1726`, `#66728A` | same |

Rules: a type colour is always a fill with `onType` on it, never white text. Colour is never the only signal: the type's name is written next to it.
The wordmark on the band is "kurs" in `onBand` and "bul" in `typeEducation`. Status-bar icons are always light (every page starts with the band);
`StatusBarScrim` keeps a navy strip behind the status bar while a page scrolls.

Not in Design 3.0 (kept from Grafit, unchanged): `line`, `control`, `warning*`, `neutralSoft` (re-tinted to the muted colour), `excel*`.

## Shapes (`KursbulShapes`)

| Compose | Web token | Value |
|---|---|---|
| `card` | `--d3-radius-card` | 16 dp (cards, sheets, dialogs, messages) |
| `control` | `--d3-radius-control` | 24 dp (buttons, fields, chips: half a control's height, so they read as pills) |
| `logo` | `--d3-radius-logo` | 14 dp (the kurum square) |
| `quiet` | `--d3-radius-quiet` | 12 dp (kurum panel buttons, menu items) |
| `pill` | `--radius-pill` | fully round (type pills, status pills, dots, segmented switch) |

## Sizes (`KursbulSpacing`) and type (`KursbulType`)

| Compose | Web token | Value |
|---|---|---|
| `fieldBox` | `--d3-h-field` | 56 dp (the round search field and its funnel) |
| `typePill` | `--d3-h-type` | 46 dp (the pill itself is at least the 48 dp touch size) |
| `typeDot`, `typeDotIcon` | `--d3-size-dot`, `--d3-size-dot-icon` | 30 dp, 16 dp |
| `logo`, `logoBand` | `--d3-size-logo-phone`, `--d3-size-logo-band` | 52 dp |
| `stripe` | `--d3-h-stripe` | 6 dp (five equal colours: sports, art, music, crafts, education) |
| `overlap` | `--d3-overlap-phone` | 44 dp (how far the first card rises over the band) |
| `segment` | `--d3-h-seg` | 44 dp (web 36; taller for touch) |
| `progressBar` | `--d3-h-bar` | 8 dp (a step of the course finder strip) |
| `authWidth` | `--d3-w-auth` | 480 dp |
| `target` | `--btn-h` on touch | 48 dp (buttons, fields); `touch` 48 dp is the smallest tap target |
| `bandBrand`, `bandAuthBrand` | `--d3-brand-phone`, `--d3-brand-auth-phone` | 1.9 × 15 sp, 3.25 × 15 sp |
| `bandTitle` + `bandTitleTracking` | `--d3-fs-h1-phone`, `--d3-ls-h1` | 2.1 × 15 sp, -0.04 em, weight 900 |
| `lead` | `--d3-fs-lead` | 1.15 × 15 sp |
| `cardTitle` | `--d3-fs-h2` | 1.2 × 15 sp (the web 1.5 rem is larger than a phone card needs), weight 900 |
| `row`, `price` | `--d3-fs-row`, `--d3-fs-price` | 1.2 × 15 sp, 1.15 × 15 sp, weight 800 |

Font: Figtree variable font (`res/font/figtree.ttf`, already bundled), weights 400 / 500 / 600 / 700 / 750 / 800 / 900.

## Shared pieces (`ui/components/`)

| Piece | What it is | Web counterpart |
|---|---|---|
| `Band` | navy area, court lines at 8 %, content, five-colour stripe; pads for the status bar | `.d3-band` + `CourtLines` |
| `Modifier.courtLines`, `TypeStripe` | the lines and the stripe on their own (filter sheet and finder headers) | `CourtLines.vue`, `.band::after` |
| `Modifier.pullUp(overlap)` | a card rising over the band's foot | `margin-top: -var(--d3-overlap)` |
| `BandTitle`, `BandLead`, `BandChip` | white heavy title, sentence, glass pill (back, Kapat, Kurs bulmama yardım et) | h1 / `.pill` on the band |
| `TypePills`, `TypeDot` | five type pills on the band, sideways scroll; chosen = type colour with dark text | `TypePills.vue` |
| `CourseRow` (feature/search) | type-colour logo square with initials, branch pill, name, kurum, facts, price, heart | `CourseRowD3.vue` |
| `PrimaryButton`, `SecondaryButton`, `DangerButton`, `QuietButton` | blue pill, soft blue pill, soft coral pill with coral text, plain link | `.btn` |
| `DialogButtons` | a confirmation dialog's buttons: the action full width, Vazgeç as a full-width `SecondaryButton` under it | `ConfirmDialog` actions |
| `KursbulTextField`, `DropdownField` | rounded (24 dp) field in `field` colour, no border; blue ring only when focused | `.field` |
| `SectionCard`, `D3Card`, `SurfaceBox` | 16 dp white card; the section heading has a coloured bar (the course and kurum pages give each section its own fixed colour, the same as the web: `Section(title, accent)`) | card heading |
| `SegmentedSwitch` (`ChoiceTiles` uses it) | one rounded track in `field`, chosen segment blue | Görünüm switch |
| `AuthFrame` | band with the big centred wordmark and the one-line pitch, then the card with the centred title | `AuthFrame.vue` |
| `PageFrame` (`quiet = true` for the kurum panel) | band with the title, then the cards; the quiet one has a shorter band | `.d3-theme`, `.d3-quiet` |
| `ProviderLogo(typeColor = …)` | picture, or initials in a square filled with the type colour | row logo |

Type icons (our own outline set, 24 dp, stroke 2.2): `ic_type_sports` (volleyball), `ic_type_art` (pencil), `ic_type_music` (note),
`ic_type_crafts` (sewing button), `ic_type_education` (open book).

## Kurum panel (quiet, as the web; 2026-12-26)

All inside `PageFrame(quiet = true)`; the parts read `LocalQuietPanel`.

- **Buttons:** `PrimaryButton` blue for saving; `GoButton` sports green with dark text for publish, contact and Excel; `DangerButton(soft = true)` soft red with red text and the circled X on a page, full coral only in dialogs (and "Başvuruya kapat" on the course page). Corners come from `controlShape()`. `SecondaryButton(compact = true)` has narrower sides, for three buttons in one row (Malzeme list). `DangerButton(compact = true)` is a low box close around its text (Engelle in a conversation's head); the tap area stays 48 dp.
- **Under the header:** a card or a full-width button may overlap the coloured stripe; a small chip may not, so a page that starts with chips has an `s5` space first. Exception: the sort on kurum Mesajlar, its only tool, stands over the stripe at the left (owner 2026-12-27).
- **Filters of a kurum list:** one stands on the page, two or more behind "Filtreler" (owner 2026-12-27).
- **One action on a row card** stands at the right in the middle of the height (`ActionCard`), not on a line of its own.
- **Messages:** `MessageBox` with an × (`onClose`); success closes by itself. Warning yellow, error coral tint.
- **Headings:** a small round dot in the page's tone (`SectionCard` / `PanelGroupCard`, `DotHeading`). No dot inside a tinted label.
- **Labels:** `StatusPill(PillKind)`: green good, red a negative end, yellow waiting for the tryout, grey the rest. `DiscountPill` for İndirim; the menu shows its counts in a badge.
- **Numbers:** `ToneTile` (a soft tile in one tone); a coloured line on the left of a row is `leftBar`.
- **Fields:** the active field has a 2 dp ring in `focus`; `optional()` adds "(isteğe bağlı)"; `DateField(min, max, error)` greys the other days; dropdowns can have group headings.
- **Filters:** a set filter is a `RemovableChip`; `RemoveButton` for pictures and rows.
- **Conversation on the kurum side:** white head, own messages blue, the other side grey, no initials, a bare blue send icon inside the field (no box), the course name is a blue link to the course.

## Maps (`ui/map/`, `feature/search/SearchMapPane.kt`, `VenueMap.kt`)
No new colour tokens: the map reads `KursbulTheme.colors` and turns them into `#RRGGBB` for the style (`toMapColor()`).
- Basemap: OpenFreeMap `positron` (light) and `dark` (dark theme).
- Search pin (as the web `PinMap.vue`): a teardrop (viewBox 28 x 38, drawn 48 x 65 dp, tip on the point), `primary` fill, `bg` ring 1.5, the count in `onPrimary` bold (13 / 11 from 10 / 9 from 100) or a white dot for one course. All pins are blue, no type colour. Wide-view bubble: `primary` disc, `bg` ring 2 dp, white bold count, 48 / 60 / 72 dp (under 10 / 10-99 / 100+). Drawn by `MapMarkers` as style images in one SymbolLayer.
- Venue marker (course Yer, kurum Konumlar): MapLibre's own default marker in `primary` blue, as on the web, with a white dot; no halo, no type colour.
- Status chip and pin card: `surface`, pill / card shapes; card text `ink` / `muted`; map background while loading `sunk`.

## Chat (Mesajlar)

- Conversation head: a short band (`Band(bottom = s4, stripe = false)`, no five-colour stripe so the thread reads calmer; owner 2026-12-20) with back, kurum logo, name and course, each with a chevron when it opens a page; actions are icon-only at the right; Engelle is the circled X in `danger` (coral) so it reads as a warning (owner 2026-12-20).
- Message bubbles: own = `primary` with `onPrimary`, 16 dp corners and a 4 dp corner at the bottom right; the kurum's = `surface` with a 4 dp bar in the kurum's accent (one of the five type colours chosen by a stable hash of the kurum id) and a 4 dp corner at the bottom left. Thread background = `field`. Date pills = music yellow at 22 % over the surface.
- Application steps are quiet centred lines (info icon, muted).
- Composer: pill field in `field` colour and a round icon-only send button (48 dp) in `typeSports` green with an `onType` icon (owner 2026-12-20).
- Şikayet et: the flag sits at the bottom left of the kurum's message, the time at the bottom right (owner 2026-12-20).

## Profil settings pages

- Every settings page is a `PageFrame` with the back-arrow band title (`BackTitleRow`) and `SectionCard`s; messages sit above the cards (`MessageBox`).
- Switches (Bildirim ayarları): `SwitchRow` in `feature/profile`: a `field`-coloured row with 16 dp corners, the label in `ink` semi-bold, a Material switch with the `primary` track when on and a `muted` outline when off; the whole row is the touch target (48 dp at least).
- İlgi alanları picker: the course type's `TypeDot` and name as the group heading, then `FilterChip`s (chosen = `primary`); "+ Daha fazla" is a chip of the same shape.
- Verilerimi indir uses the `ic_download` icon (arrow into a tray, 2.2 stroke like the rest); "İlgi alanları ekle" uses `ic_plus`.

## Şikayet et on course and kurum pages

- The band's top row (`BackRow` in `feature/search/PageParts.kt`): "Geri" at the left, "Şikayet et" at the right for a signed-in account: a `BandChip` with the flag icon, coral text and a coral fill at 22% (the web `.btn.flag`, soft red). Owner 2026-12-20: a red flag button, up top, not a link at the foot.

## Pagination

- **No page numbers on the phone** (owner 2026-12-27; the web keeps them): a list grows while the person scrolls (`LoadMore`). A list with something under it that must stay in reach has a "Daha fazla göster" button instead (`auto = false`).
