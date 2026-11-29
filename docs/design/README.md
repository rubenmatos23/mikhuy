# Mikhuy — UI design handoff

Source of truth: the "Mikhuy — Main Screen" design canvas in Claude (claude.ai). This folder is a snapshot of it for implementation. Product rules live in `../mvp-spec.md`.

Design snapshot: **v2** (2026-11-29): v1 screens plus cooking mode. Implementation progress per screen is tracked in `STATUS.md`.

## How to read the mockups

Each `*.dc.html` file is one screen, drawn at **844 × 390 px** (a phone held in landscape, 1 px = 1 dp).

- The markup inside `<x-dc>` is plain HTML with inline styles: read sizes, paddings, radii, colors and font weights from there.
- `<sc-for list="{{dishes}}" as="dish">` repeats its content once per item; the items are the sample data in the `<script>` at the bottom of the file.
- `{{dish.name}}` etc. are values from that sample data.
- Ignore `support.js`, `data-props` and the `DCLogic` class: they only power the design tool.
- The map shapes are simplified placeholder polygons. The real app needs a real world map (see "World map" below).
- Dish photos, the splash image and recipe texts are placeholders / sample content.

| File | Screen |
| --- | --- |
| `Splash.dc.html` | 1 · Splash with placeholder image, logo, tagline, loading bar |
| `Main.dc.html` | 2 · World map (home) |
| `CountrySelected.dc.html` | 3 · Country selected, in progress (Mexico, 3 of 5) |
| `CountryConquered.dc.html` | 4 · Country selected, conquered (Peru, 5 of 5) |
| `DishDetail.dc.html` | 5 · Dish detail (Pozole rojo) |
| `CookPrep.dc.html` | 6 · Cooking mode: prep checklist (v2) |
| `CookStep.dc.html` | 7 · Cooking mode: one step (v2) |
| `CookFinish.dc.html` | 8 · Cooking mode: finish and photo (v2) |
| `canvas.json` | Layout of the canvas and the designer notes |

## Global rules

- **Landscape only**, on Android and iOS.
- **Dark theme only** for now.
- **App shell**, the same on every screen after the splash:
  - Top bar, 46 dp: logo "Mikhuy" · "Conquered" progress bar + "1 / 30 · 3%" · "Chef XP 1,240" + level badge · settings button (opens account, not designed yet) on the far right. Both stats are shown until we decide which one to keep.
  - Bottom bar, 50 dp: empty in the MVP, reserved for rivalry and challenges.
- Touch targets at least 44 dp.

## Palette "Andean Fiesta"

| Token | Hex | Use |
| --- | --- | --- |
| background | `#17112B` | Screen background (night indigo) |
| surface | `#1E1738` | Top bar, bottom bar, side panel |
| surfaceRaised | `#221A3D` | Cards, zoom buttons, ingredients card |
| surfaceItem | `#261E45` | Dish rows; also the locked-country fill |
| border | `#2C2350` | Dividers, card borders |
| borderStrong | `#3A3063` | Button outlines, flag border |
| outline | `#7B6FB5` | Not-started country outline, empty progress dots |
| textPrimary | `#F6F1FF` | Main text |
| textBody | `#E4DDF7` | Long paragraphs |
| textMuted | `#B4A9D6` | Secondary text, labels |
| saffron (primary) | `#FFB627` | Rewards and main action: conquered countries, progress bar, filled dots, "Start cooking", logo. Pressed edge `#C7841A` |
| magenta (accent) | `#FF4F79` | Selection outline, level badge, section titles |
| teal (progress) | `#2EC4B6` | Countries in progress, scores, ingredient amounts, secondary button |
| onPrimary | `#17112B` | Text on saffron / magenta |

## Typography

- **Fredoka** (600/700): logo, titles, buttons, badges. Logo 21 sp in the top bar, 64 sp on the splash; screen titles 22–24 sp.
- **Nunito** (600/700/800): all other text. Body 13 sp, labels 11–12 sp.
- Both are Google Fonts under the SIL Open Font License: bundle the .ttf files as Compose resources.

## World map

- Pinch to zoom, drag to pan, double-tap to zoom in, plus the +/− buttons bottom-right.
- Country states (derived from the player's progress):

| State | Rule | Look |
| --- | --- | --- |
| Locked | Country has no recipes yet | Fill `#261E45` |
| Not started | Has recipes, 0 dishes cooked | No fill, outline `#7B6FB5` 1.4 dp, so the shape stays recognisable |
| In progress | 1–4 of 5 dishes cooked | Fill teal `#2EC4B6` |
| Conquered | All 5 dishes cooked | Fill saffron `#FFB627` |
| Selected (any state) | Tapped by the player | Magenta `#FF4F79` outline 4 dp + a pill badge with 5 dots (filled saffron = cooked, outline = not yet) |

- Legend bottom-left on the home map (Locked, Not started, In progress, Conquered).
- Tapping a locked country shows a short "Coming soon" hint (decided 2026-11-22): a small pill at the top center of the map, in the legend style, with the country name and "· Coming soon" in saffron; it fades out after about 2 seconds. The current selection does not change. Not designed in detail yet.

## Interactions

1. Splash → world map.
2. Tap an available country → the map shrinks to the left, the country is outlined in magenta with its dots, and a 330 dp panel slides in from the right with the country name, its 5 dots, "x of 5 cooked", and its 5 dishes (photo, name, difficulty · time, and either "✓ score" in teal or a saffron "Cook" pill). Close button (×) returns to the full map.
3. Tap a dish → full-screen **dish detail** (map and panel hidden, top and bottom bars stay): back button, dish name, "Country · difficulty · time · servings", country flag top-right; left column About + History (scrolls), right column Ingredients card with a −/+ servings stepper (amounts scale); bottom row: country progress dots + status text, "Upload image" (outlined teal) and "Start cooking" (saffron, raised).
4. Back from dish detail → the map with the same country still selected.

## Cooking mode (v2)

Opened by "Start cooking" on the dish detail screen. Flow: prep checklist → step 1 … step N → finish.

- **Full screen:** the stats top bar and the bottom bar are hidden. A slim 52 dp header instead: exit (×, back to dish detail), dish name with a status line ("Prep · get ready", "Step 3 of 8", "All steps done"), a segmented progress bar with one segment for prep plus one per step (done = saffron, current = magenta, upcoming = `#2C2350`), and the country flag.
- **Screen stays awake** for the whole of cooking mode and goes back to normal when the player leaves it (Android `keepScreenOn`, iOS `isIdleTimerDisabled`, behind one shared `KeepScreenOn()` composable).
- **No timers** in the MVP.
- **Prep checklist** (`CookPrep.dc.html`): two cards, Ingredients (amounts scaled to the servings chosen on dish detail, two columns) and Tools, each row a checkbox. Ticking is optional. Bottom bar: an instruction box on the left, "Tick what you have ready before you start" (teal border, checkbox icon), and the "Let's cook" button on the right.
- **"Let's cook" pulse:** the button loops between 1.0× and 1.2× its size (about 1.2 s per cycle, ease-in-out, scaling from its centre) to invite the tap; it stops once tapped. Make sure it never clips at 1.2×.
- **Step** (`CookStep.dc.html`): three columns: step photo (later a short looping clip; placeholder until media exists), the step text in large type (20 sp, bold) with an optional "Chef's tip" box, and a "For this step" card listing only the ingredients the step uses, with scaled amounts. Bottom bar: "Back" (outlined) bottom-left, "Next step" (saffron) bottom-right. Swiping left/right also moves between steps. Back on step 1 returns to the prep checklist.
- **Finish** (`CookFinish.dc.html`): "Your <dish> is ready!", a line asking the player to serve it and take a photo, the country's 5 progress dots with the next one outlined in magenta ("A score of 50+ makes Mexico 4 of 5"), and a "Tips for a better score" card. Bottom bar: "Back to steps" and "Take photo" (saffron, camera icon). "Take photo" opens the in-app camera; until the camera and AI scoring exist it is a stub.
- **Content:** steps come from `content/{country}/steps/{dishId}.json` (tools; per step: text, ingredient ids, optional tip, image, video). Recipe ingredients need stable `id`s so a step can reference them.

## Open decisions (do not guess; leave as stubs)

- "Upload image": in-app camera only, or gallery allowed for this button? Until decided, the button does nothing.
- Top bar stat: Conquered %, Chef XP, or both. Show both for now.
- Settings / account screen: not designed yet.
- Camera screen and the score result screen: not designed yet.
