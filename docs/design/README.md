# Mikhuy — UI design handoff

Source of truth: the "Mikhuy — Main Screen" design canvas in Claude (claude.ai). This folder is a snapshot of it for implementation. Product rules live in `../mvp-spec.md`.

Design snapshot: **v3** (2026-12-06): v2 plus dish detail without bars, settings, passport, and data from per-screen JSON (see `../api/README.md`). Implementation progress per screen is tracked in `STATUS.md`.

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
| `DishDetail.dc.html` | 5 · Dish detail (Pozole rojo), not cooked yet |
| `DishDetailCooked.dc.html` | 5b · Dish detail, already cooked (v3) |
| `CookPrep.dc.html` | 6 · Cooking mode: prep checklist (v2) |
| `CookStep.dc.html` | 7 · Cooking mode: one step (v2) |
| `CookFinish.dc.html` | 8 · Cooking mode: finish and photo (v2) |
| `Login.dc.html` | 13 · Login: first time or signed out (v4) |
| `LoginExpired.dc.html` | 13b · Login after the session expired (v4) |
| `ScoreLow.dc.html` | 8b · Score below 50: popup (v3) |
| `ScoreLowPending.dc.html` | 8c · Score below 50: popup with a review already pending (v3) |
| `Settings.dc.html` | 9 · Settings (v3) |
| `Passport.dc.html` | 10 · Passport: continents — **not used**, kept for reference only (do not build) |
| `PassportContinent.dc.html` | 11 · Passport (v3): continent rail and countries |
| `PassportCountry.dc.html` | 12 · Passport: cooked dishes of a country (v3) |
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

## v3 changes

### Dish detail: full screen
- No stats top bar and no bottom bar any more. The dish header (back, name and details, flag) is the top bar: 60 dp, surface `#1E1738`, bottom border `#2C2350`. The content moves up and gains the freed height.
- The top and bottom bars now appear only on the map screens.
- **Dish status replaces the country dots** bottom-left (the dots showed the country's progress, not the dish's). Two states, as a pill with a 1.5 dp border, tinted background and icon:
    - Not cooked: saffron `#FFB627`, star icon, "You haven't cooked this dish yet" (`DishDetail.dc.html`).
    - Cooked (any attempt, including one below 50): teal `#2EC4B6`, check icon, "Already prepared · highest score 81" with the player's best score (`DishDetailCooked.dc.html`).

### Home data from JSON
- The world map and its top bar read `home.json` (future `GET /home`): XP, level, conquered / total, and the state of every country that has recipes. A map country missing from the list is locked. Contract and example: `../api/README.md`, `../api/home.json`.
- The top bar keeps both stats, now from this payload: "Conquered x / y · %" and "Chef XP" with the level badge.

### Network
- Android manifest gets the `INTERNET` permission. iOS needs none (HTTPS only).
- Each endpoint sits behind a repository with a local JSON source (default for now) and a remote source (configurable base URL), as described in `../api/README.md`.

### Score below 50: popup (`ScoreLow.dc.html`, `ScoreLowPending.dc.html`)
- Shown after the AI scores the photo, when the score is below 50: a modal dialog (580 dp wide, `#221A3D`, radius 22) over the dimmed screen (`rgba(10, 6, 24, 0.72)`).
- Content: the player's photo with the score in a magenta ring; title "So close! This one doesn't count yet"; text with the score, the 50 needed for the country, and that the attempt **still counts for the weekly streak** and the dish can be cooked again anytime; the AI tip in a teal box ("Tip for next time").
- Buttons: "Request manual review" (outlined teal) and "OK" (saffron). OK closes the popup and returns to dish detail. "Request manual review" sends this attempt to a person on the team (normal scoring is done by AI); afterwards the popup confirms "Review requested" (simple confirmation, not designed).
- **One pending review per player.** While a review waits for its verdict, the button is disabled (grey outline `#3A3063`, text `#7B6FB5`, lock icon) and the line on the left says which review is in progress and since when (`ScoreLowPending.dc.html`).
- An attempt that counts (50 or more) does not show this popup: cooking mode closes and the dish detail shows its new status and best score, with a short "You scored 82!" message (not designed; a stamp animation will replace it).
- Data: the scoring result, see `../api/README.md` (`POST /attempts`, `attempt-result.json`) and `POST /attempts/{attemptId}/review`.

### Settings (`Settings.dc.html`)
- Opened by the settings button in the map's top bar. Full screen like dish detail: 60 dp header with back and "Settings"; no stats bar, no bottom bar.
- Left column: **profile card** (avatar or initials on magenta, display name, email, "Signed in with Google/Apple" chip, member since; this line wraps when needed). At the **right end of the profile card**, vertically centred: the **weekly cooking streak**, a saffron flame (24 dp) with a magenta core and the number of weeks (Fredoka 21 sp, saffron) in a saffron-tinted pill; always shown, and uncolored (grey flame, muted number and pill) when the streak is 0. Placeholder values until login exists. Then **4 stat tiles**: chef level, XP, dishes cooked, average score. Then the **Passport card** (saffron border): "x / y countries conquered", progress bar, "n countries started · n dishes cooked" and the "Open passport" button, which opens the Passport screen (11).
- Right column, scrolling: sections **Preferences** (language, units, default servings, diet, cooking reminders switch), **Account** (profile visibility, export my data, sign out, delete account in magenta), **About** (app version, privacy policy, terms of use, send feedback). Rows 44 dp with value and chevron. Rows that need a screen not designed yet (language picker, export, delete confirmation…) are stubs.
- Data: `settings.json` (future `GET /settings`).

### Passport
- **Flow:** Settings → Passport (11) → cooked dishes of a country (12). Back from 12 returns to 11 with the same continent selected; Back from 11 returns to Settings. The separate continents screen (`Passport.dc.html`, 10) is **not used**: the rail on screen 11 already lists the continents.
- **Passport** (`PassportContinent.dc.html`): header "Passport" with "x of y countries conquered · n dishes cooked", Back to settings. A 196 dp continent rail on the left (Antarctica left out): each item shows the continent name, "conquered / total" and a 4 dp saffron progress bar; the selected one has a magenta border and tint and its count in magenta. It **opens on the last continent the player looked at** (remembered on the device; the first time, South America). The mockup shows it after tapping Europe. On the right: the selected continent's title with its totals and its countries in two columns: flag, name, 5 progress dots, status ("4 of 5 cooked" in teal or "Not started"). Countries with progress first, then A–Z. Tap a country → its dishes.
- **Cooked dishes of a country** (`PassportCountry.dc.html`): header with back, flag, country name, "Continent · x of 5 cooked · n to conquer" and the 5 dots. Five dish cards in a row, cooked first: the player's photo (placeholder until the camera exists), name, "✓ Score n" in teal, "Cooked <date>". A dish tried below 50: photo dimmed, "Tried · 42, below 50" in magenta, "Last try <date>". A dish not cooked: dashed card, pot icon, "Not cooked yet", "Tap to cook it" (opens its dish detail). Tapping a photo opens it full screen (not designed yet).
- Flags are drawn by the app from the country code (simple stripe flags for now).
- Data: `passport.json` (continents with their countries) and `passport-country-{code}.json` (future `GET /passport/countries/{code}`).

## v4 changes: login and session

Contract and token rules: `../api/AUTH.md`.

### Login (`Login.dc.html`)
- Full screen, no bars, same palette. Left: the logo (Fredoka 56 sp, saffron), the tagline, the saffron / magenta / teal stripe and three reasons with teal icons. Right: a 360 dp card (`#221A3D`, radius 22) with "Sign in to start cooking", one line of explanation, then **"Continue with Google"** and **"Sign in with Apple"** (48 dp, pill shaped, white buttons for a dark background), and the line "By continuing you agree to the Terms of use and confirm you've read the Privacy policy" with saffron links. (Wording on purpose: players agree to the terms, but a privacy policy is information under GDPR, not something they accept.)
- The dashed circles in the mockup are placeholders: use the **official logos and button guidelines** from Google's and Apple's sign-in kits, not redrawn logos. Button texts must stay as the providers allow ("Continue with Google", "Sign in with Apple").
- Both buttons on Android and iOS, so a player keeps the same account when switching phones. On Android, Apple sign-in uses Apple's web flow.
- While signing in: the tapped button shows a spinner, both buttons are disabled. Player cancels the provider dialog: nothing happens. Error: a short magenta line above the buttons, "Sign-in didn't work. Please try again."

### Login after the session expired (`LoginExpired.dc.html`)
- Same screen; the card title becomes "Welcome back!" and a magenta notice says "Your session has expired. Sign in again to keep cooking: your progress is safe."
- The provider used last time gets a teal **"Last used"** tag (remembered on the device).

### Where the login fits in the flow
- **Splash** → no stored session → Login; a stored session → world map.
- A call that comes back with an expired session after one silent refresh → Login after session expired → after sign-in, the world map.
- **Settings → Sign out** → Login (first-time version).
- Offline is never treated as signed out.

## Open decisions (do not guess; leave as stubs)

- "Upload image": in-app camera only, or gallery allowed for this button? Until decided, the button does nothing.
- Top bar stat: Conquered %, Chef XP, or both. Show both for now.
- Settings / account screen: not designed yet.
- Camera screen and the score result screen: not designed yet.
- Full-screen photo view, language picker, export and delete-account flows: not designed yet.
- XP and level rules: not defined; the numbers come from the payloads.
- Onboarding for a new player (`isNewPlayer`), email sign-in, and linking a second provider to the same account: not designed yet.
- Terms of use and Privacy policy texts: not written yet. Both links (login screen, Settings → About) open placeholder URLs until they exist. The privacy policy must name the AI scoring provider and mention staff manual reviews.
- Success screen (score 50+), the "Review requested" confirmation, and how the player learns the review verdict (notification, badge, screen): not designed yet.
