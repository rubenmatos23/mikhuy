# Mikhuy — data contracts (v4)

Each screen that shows player data gets its own JSON, shaped exactly like the future API endpoint. Until the backend exists, the app reads the same JSON from local files. The example files in this folder are the contract: the app must parse them as they are.

| Endpoint (future) | Example file | Screen(s) |
| --- | --- | --- |
| `GET /home` | `home.json` | World map and its top bar |
| `GET /settings` | `settings.json` | Settings |
| `GET /passport` | `passport.json` | Passport (continent rail and countries) |
| `GET /passport/countries/{code}` | `passport-country-ITA.json` | Passport: cooked dishes of one country |
| `GET /countries/{code}/dishes` | `country-dishes-ITA.json` | World map: the panel with a country's 5 dishes |
| `GET /dishes/{dishId}` | `dish-ita-carbonara.json` | Dish detail |
| `GET /dishes/{dishId}/steps` | `dish-steps-ita-carbonara.json` | Cook mode, after "Start cooking" |
| `POST /attempts` | `attempt-result.json` (response) | After "Take photo": the AI score and the popup below 50 |
| `POST /attempts/{attemptId}/review` | — | "Request manual review" |
| `POST /auth/google`, `POST /auth/apple` | `auth-session.json` (response) | Login: sign in (see `AUTH.md`) |
| `POST /auth/refresh` | `auth-session.json` (response) | Silent token renewal (see `AUTH.md`) |
| `POST /auth/logout` | — | Settings → Sign out (see `AUTH.md`) |

Existing content files stay as they are: `content/countries.json`, `content/{country}/recipes.json` and `content/{country}/steps/{dishId}.json` (later also `GET /countries`). The three content endpoints use the same field names as these files, and add `version` and the player's progress.

## General rules

- All payloads carry `"version"` (an integer). The app ignores fields it does not know, so the backend can add fields without breaking older app versions.
- Country codes are ISO 3166-1 alpha-3 (`PER`, `ITA`), the same codes as the map data and the content folders.
- Dates are ISO 8601 (`"2026-11-14"`, or with time `"2026-11-14T19:32:00Z"`).
- Missing optional values are `null`, not absent.
- Every endpoint except `/auth/*` requires `Authorization: Bearer <accessToken>` and answers `401` when the token is missing or expired. Sign-in, token renewal and sign-out are described in `AUTH.md`.
- The example files list only a few countries to stay short; the real payloads list every country that has recipes, so `countries[]` matches `total`.
- Scores are integers 0–100. A dish **counts** at 50 or more.
- The app keeps the game rules in the shared module (country state from dishes cooked, conquered count). They stay as a fallback and for tests, but when a payload states a value (for example a country's `state`), the payload wins.

## `GET /home` — world map

Everything the home screen needs in one call: the top-bar numbers and how each country is drawn.

- `player.xp`, `player.level`: shown in the top bar. XP rules are not defined yet; the backend decides the numbers.
- `progress.conquered` / `progress.total`: the "1 / 30" and the percentage in the top bar (the app computes the percentage).
- `countries[]`: one entry per country that has recipes. `state` is `not_started`, `in_progress` or `conquered`; `dishesCooked` and `dishesTotal` drive the 5 dots when the country is selected.
- **A map country that is not in `countries[]` is drawn as locked.**
- The country shapes stay bundled in the app (they never come from this endpoint).

## `GET /settings` — settings

- `profile`: from the Google / Apple sign-in. Until login exists, a placeholder profile. `avatarUrl` may be `null`: show initials.
- `stats`: the four tiles (level, XP, dishes cooked, average score) plus `bestScore`, `countriesStarted` and `streakWeeks`.
- `streakWeeks`: consecutive calendar weeks (**Sunday–Saturday**, in the player's time zone) with at least one dish cooked, counting the current week once it has one. The backend computes it; the flame next to the name is always shown, and is uncolored at 0. The time zone comes from the `X-Time-Zone` header (see Network).
- `passport`: the summary on the Passport card.
- `preferences`: language, units, default servings, diet filters, cooking reminders. Changing one will later be `PATCH /settings/preferences` with only the changed fields; for now the app keeps changes locally.
- `account`: profile visibility and plan (`free` for the MVP; ready for premium later).
- Links in the About section (privacy policy, terms) and the app version are app constants, not part of this payload.

## `GET /passport` — continents and their countries

One call for the whole passport screen, so switching continents in the rail is instant (the data is small: about 30 countries at launch).

- `summary`: the header line.
- `continents[]`, in display order, Antarctica left out. Each has its totals and `countries[]` (only countries that have recipes), already sorted: countries with progress first, then A–Z.
- `flag`: not in the payload. The app draws flags from the country code (bundled assets).

## `GET /passport/countries/{code}` — cooked dishes of a country

- `dishes[]`, all 5 dishes of the country, sorted: cooked, then tried, then not cooked.
- `status`: `cooked` (best score 50+), `tried` (cooked, best score below 50), `not_cooked`.
- `photoUrl`: the player's own photo of their best attempt; `null` until the camera and uploads exist (show the placeholder).
- `bestScore`, `cookedAt`: of the best attempt; `null` when not cooked.

## `GET /countries/{code}/dishes` — dishes of a country

What the panel needs when the player taps a country. Recipe text and ingredients are not here; they come from `GET /dishes/{dishId}`.

- `state`, `dishesCooked`, `dishesTotal`: same meaning and values as in `GET /home`.
- `dishes[]`: all 5 dishes, in recipe order (the order of `recipes.json`), not sorted by progress.
- `difficulty`: `Easy`, `Medium` or `Hard`. `timeMinutes`: total time.
- `status`, `bestScore`: same rules as `GET /passport/countries/{code}`. A `tried` dish has a `bestScore` below 50.
- `image`: the recipe photo, not the player's own photo (that is `photoUrl` in the passport).
- `404` with `{ "version": 1, "error": "country_not_found" }` for an unknown or unpublished country.

## `GET /dishes/{dishId}` — dish detail

- The dish fields of the country list, plus `about`, `history` and `ingredients[]`.
- An ingredient has either an `amount` (a number, with a `unit` or `null` for a count such as 4 egg yolks) or a `label` for quantities that do not scale (`"To taste"`, `"1 handful"`). The other fields are `null`.
- Amounts are for `servings` people; the app scales them. Units: `g`, `kg`, `ml`, `l`, `tsp`, `tbsp`.
- `404` with `{ "version": 1, "error": "dish_not_found" }` for an unknown or unpublished dish.

## `GET /dishes/{dishId}/steps` — cook mode

One call for the whole recipe, so losing the connection while cooking does not stop the player.

- `tools[]`: shown before the first step. `serve`: the text of the finish screen, before "Take photo".
- `steps[]`, in cooking order. `ingredients` lists ingredient ids of the same dish; names and amounts come from `GET /dishes/{dishId}`.
- `tip`, `image`, `video`: `null` when the step has none.
- Starting to cook is not reported to the backend; progress stays on the device until `POST /attempts`.
- `404` as in `GET /dishes/{dishId}`.

## Images and videos in recipe content

`image` and `video` are full public `https` URLs, or `null`. The payload never contains the file itself; the app loads each one separately.

## `POST /attempts` — score a photo

The app uploads the photo of a cooked dish (`dishId` + image); the backend runs the AI scoring and answers with `attempt-result.json`.

- `score` 0–100 and `counts` (`score >= 50`). `breakdown`, `compliment` and `tip` come from the AI.
- Every scored attempt counts for the weekly streak, whatever the score; `streakWeeks` is the updated value.
- `manualReview.canRequest`: `false` while the player has a review waiting for its verdict; `pending` then describes that review (dish, date) for the line in the popup. Only one pending review per player.

Any other answer means that no attempt was saved: best score, progress and streak stay as they were.

| Status | Body | Meaning |
| --- | --- | --- |
| `422` | `{ "version": 1, "error": "retake_needed", "reason": "not_food" }` | The photo cannot be scored; ask for another one. |
| `429` | `{ "version": 1, "error": "scoring_limit_reached" }` | No scored photos left today. |
| `429` | `{ "version": 1, "error": "retake_limit_reached", "resetsAt": "2026-12-06T05:00:00Z" }` | No retakes left today. `resetsAt` is the next local midnight, in UTC. |
| `503` | `{ "version": 1, "error": "scoring_unavailable" }` | Technical problem; the player can try again. Counts for no limit. |

- `reason`: `not_food`, `wrong_dish`, `not_a_real_dish` (a screen, a printout or a drawing) or `duplicate_photo` (a photo that already got a score, from any player).
- Scored photos per day: 1 on the `free` plan and 5 on `premium` by default. Only a saved score uses one; retakes and errors do not.
- Retakes per day: 3 `422` answers by default, for any reason and across all dishes.
- A day is the player's local day, from `X-Time-Zone`. A photo that is still being scored holds a place in both limits, so a second upload at the same time can get a `429`.
- The answer can take almost a minute when the AI is slow: give this request a longer timeout.

## `POST /attempts/{attemptId}/review` — request a manual review

- Sends the attempt to a person on the team. Answers `201` with `{ "reviewId": "…", "status": "pending" }`, or `409` when the player already has a pending review.
- The verdict later sets the attempt's final score; if it reaches 50, the dish counts. How the player is told is not designed yet.

## Content change needed

`content/countries.json` gets the continent of each country, so local passport data can be built from it:

```json
{ "countries": [ { "code": "PER", "name": "Peru", "continent": "south-america" } ] }
```

Continent ids: `africa`, `asia`, `europe`, `north-america`, `oceania`, `south-america`.

## Network

- Android: add `<uses-permission android:name="android.permission.INTERNET" />` to `androidApp/src/main/AndroidManifest.xml`.
- iOS needs no permission; the backend must use HTTPS (App Transport Security).
- Every request carries the device's IANA time zone in a header, `X-Time-Zone: America/Lima`. The backend stores it on the player and dates each attempt in that zone (for the weekly streak).
- Each endpoint sits behind one repository interface with two sources: local JSON (default for now) and remote (a configurable base URL). A failed remote call falls back to the last cached copy.
