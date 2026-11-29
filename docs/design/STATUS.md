# Design → implementation status

How to use this file:
- The design canvas in Claude is the source of truth. When a screen changes there, its `.dc.html` file in this folder is replaced and its row below goes back to **Design changed**, with a line in the change log.
- Claude Code implements every row that is not **Implemented**, then sets it to **Implemented** with the date.
- Git history of this folder shows exactly what changed in each design version.

| Screen | File | Design version | Status | Notes |
| --- | --- | --- | --- | --- |
| Theme (colors, fonts) | README.md | v1 | Implemented 2026-11-22 | Palette "Andean Fiesta", Fredoka + Nunito. Fredoka has no Czech háček letters (č, ř, ě…): titles fall back to the system font for those letters |
| App shell (landscape, top bar, bottom bar) | README.md | v1 | Implemented 2026-11-22 | Settings button is a stub. Chef XP / level are fixed sample values. Android hides the system bars (swipe to show) |
| Splash | Splash.dc.html | v1 | Implemented 2026-11-22 | Placeholder image |
| World map | Main.dc.html | v1 | Implemented 2026-11-22 | Natural Earth 1:110m (public domain), Natural Earth projection, built by tools/map/build-world-map.mjs. Antarctica left out. Pinch verified only via unit tests so far |
| Country selected, in progress | CountrySelected.dc.html | v1 | Implemented 2026-11-22 | Map pans if the selected country would be hidden by the panel. Tapping the sea does nothing; × or system Back closes |
| Country selected, conquered | CountryConquered.dc.html | v1 | Implemented 2026-11-22 | |
| Dish detail | DishDetail.dc.html | v1 | Implemented 2026-11-22 | "Upload image" and "Start cooking" are stubs. Servings 1–12, metric only. Cooked dish status reads "best score N" (not designed yet). Flags are simplified drawings for the 5 sample countries |
| "Coming soon" hint for locked countries | README.md | v1 | Implemented 2026-11-22 | Not designed in detail; see README "World map" |
| Cooking mode shell (header, progress bar, keep screen awake) | README.md | v2 | Implemented 2026-11-29 | Opened by "Start cooking" on dish detail; hides top and bottom bars. No timers. System Back goes to the previous page (prep → dish detail); not designed, same as the on-screen Back. Servings chosen on dish detail carry into cooking and are kept on exit. iOS keep-awake (`idleTimerDisabled`) not yet built or tested on a Mac |
| Cooking: prep checklist | CookPrep.dc.html | v2 | Implemented 2026-11-29 | Instruction box bottom-left; "Let's cook" pulses 1.0–1.2× until tapped once. Ticks are kept only while cooking that dish |
| Cooking: step | CookStep.dc.html | v2 | Implemented 2026-11-29 | Step files content/{country}/steps/{dishId}.json with ingredient ids; sample steps (not tested recipes) for all 25 sample dishes. Photo placeholder until media exists. "For this step" is hidden when a step uses no ingredients. Swipe threshold 64 dp |
| Cooking: finish and photo | CookFinish.dc.html | v2 | Implemented 2026-11-29 | "Take photo" stays a stub until the camera exists. Title uses the full dish name ("Your pozole rojo is ready!"); the serve line comes from the step file. Photo tips are fixed text for every dish. A dish that already counts shows "Your best score is N. Beat it!" (not designed) |

## Change log

- **v2 · 2026-11-29** — Cooking mode: prep checklist, one step per screen, finish and photo. Screen stays awake; no timers.
- **v1 · 2026-11-13** — First handoff: splash, world map, country selected (in progress and conquered), dish detail.
