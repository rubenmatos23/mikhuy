# Design → implementation status

How to use this file:
- The design canvas in Claude is the source of truth. When a screen changes there, its `.dc.html` file in this folder is replaced and its row below goes back to **Design changed**, with a line in the change log.
- Claude Code implements every row that is not **Implemented**, then sets it to **Implemented** with the date.
- Git history of this folder shows exactly what changed in each design version.

| Screen | File | Design version | Status | Notes |
| --- | --- | --- | --- | --- |
| Theme (colors, fonts) | README.md | v1 | Implemented 2026-11-22 | Palette "Andean Fiesta", Fredoka + Nunito. Fredoka has no Czech háček letters (č, ř, ě…): titles fall back to the system font for those letters |
| App shell (landscape, top bar, bottom bar) | README.md | v3 | Implemented 2026-12-06 | v3: top and bottom bars only on the map screens. Settings button is a stub. Chef XP / level come from home.json. Android hides the system bars (swipe to show) |
| Splash | Splash.dc.html | v1 | Implemented 2026-11-22 | Placeholder image |
| World map | Main.dc.html | v1 | Implemented 2026-11-22 | Natural Earth 1:110m (public domain), Natural Earth projection, built by tools/map/build-world-map.mjs. Antarctica left out. Pinch verified only via unit tests so far |
| Country selected, in progress | CountrySelected.dc.html | v1 | Implemented 2026-11-22 | Map pans if the selected country would be hidden by the panel. Tapping the sea does nothing; × or system Back closes |
| Country selected, conquered | CountryConquered.dc.html | v1 | Implemented 2026-11-22 | |
| Dish detail | DishDetail.dc.html | v3 | Implemented 2026-12-06 | v3: no stats top bar, no bottom bar; the dish header is the 60 dp top bar (shared `ScreenHeader`). Earlier notes: "Upload image" and "Start cooking" are stubs. Servings 1–12, metric only. Cooked dish status reads "best score N" (not designed yet). Flags are simplified drawings for the 5 sample countries |
| "Coming soon" hint for locked countries | README.md | v1 | Implemented 2026-11-22 | Not designed in detail; see README "World map" |
| Cooking mode shell (header, progress bar, keep screen awake) | README.md | v2 | Implemented 2026-11-29 | Opened by "Start cooking" on dish detail; hides top and bottom bars. No timers. System Back goes to the previous page (prep → dish detail); not designed, same as the on-screen Back. Servings chosen on dish detail carry into cooking and are kept on exit. iOS keep-awake (`idleTimerDisabled`) not yet built or tested on a Mac |
| Cooking: prep checklist | CookPrep.dc.html | v2 | Implemented 2026-11-29 | Instruction box bottom-left; "Let's cook" pulses 1.0–1.2× until tapped once. Ticks are kept only while cooking that dish |
| Cooking: step | CookStep.dc.html | v2 | Implemented 2026-11-29 | Step files content/{country}/steps/{dishId}.json with ingredient ids; sample steps (not tested recipes) for all 25 sample dishes. Photo placeholder until media exists. "For this step" is hidden when a step uses no ingredients. Swipe threshold 64 dp |
| Cooking: finish and photo | CookFinish.dc.html | v2 | Implemented 2026-11-29 | "Take photo" stays a stub until the camera exists. Title uses the full dish name ("Your pozole rojo is ready!"); the serve line comes from the step file. Photo tips are fixed text for every dish. A dish that already counts shows "Your best score is N. Beat it!" (not designed) |
| Home data from JSON (`GET /home`) | ../api/README.md | v3 | Implemented 2026-12-06 | Top bar (conquered / total, XP, level), map states and cooked counts (badge dots, panel, dish detail, cook finish) from home.json; countries missing from the list are locked. A listed country without recipes in the app shows "Coming soon". If home cannot be loaded, the game rules on the sample progress decide. The per-dish scores in the country panel still come from the sample progress: home.json has no per-dish data |
| Network: INTERNET permission + data sources | ../api/README.md | v3 | Implemented 2026-12-06 | Repository per endpoint: local JSON (default, `files/api/<path>.json`) and remote (Ktor) with base URL from local.properties / Info.plist; failed remote calls fall back to the last cached copy. Every request sends `X-Time-Zone`. POST endpoints simulated locally (sample score 42, one pending review per player). Contract tests parse docs/api as golden files. iOS (Darwin engine, NSUserDefaults, Info.plist keys) not yet built on a Mac. Not used by screens yet (M2–M5) |
| Content: continent per country | ../api/README.md | v3 | Implemented 2026-12-06 | countries.json entries are now objects: code, name, continent |
| Score below 50: popup + manual review | ScoreLow.dc.html, ScoreLowPending.dc.html | v3 | To implement | Needs the scoring result; until camera and AI exist, trigger it from a debug/sample attempt. One pending review per player; button disabled while pending |
| Settings | Settings.dc.html | v3 | Implemented 2026-12-06 | Opened by the settings button; Back returns to the map with its selection. Data from settings.json, reloaded on every visit; profile is the placeholder from the payload until Google/Apple login; avatar shows initials. Streak flame at the right end of the profile card, hidden at 0. "Cooking reminders" switch is kept on the device until `PATCH /settings/preferences` exists (its off look is not designed). All other rows are stubs (language, units, servings, diet, visibility, export, sign out, delete, privacy, terms, feedback). App version from the build. "Open passport" is wired in the next step. Load error without cache: plain "Try again" (not designed) |
| Passport: continents | Passport.dc.html | v3 | Dropped | Not built: screen 11's continent rail replaces it. Kept on the canvas for reference |
| Passport (continent rail and countries) | PassportContinent.dc.html | v3 | To implement | Opened by "Open passport" in settings; Back returns to settings. Opens on the last continent looked at (stored on the device; South America the first time). Data from passport.json |
| Passport: cooked dishes of a country | PassportCountry.dc.html | v3 | To implement | Back returns to the passport with the same continent selected. Data from passport-country-{code}.json; photos are placeholders until the camera exists |

## Change log

- **v3 · 2026-12-06** — Dish detail without top and bottom bars; settings; passport (continents, countries, cooked dishes); per-screen JSON contracts in docs/api (home, settings, passport); INTERNET permission.
- **v2 · 2026-11-29** — Cooking mode: prep checklist, one step per screen, finish and photo. Screen stays awake; no timers.
- **v1 · 2026-11-13** — First handoff: splash, world map, country selected (in progress and conquered), dish detail.
