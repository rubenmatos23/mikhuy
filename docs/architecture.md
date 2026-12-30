# Mikhuy — architecture

Status: **draft for review** (2026-12-06). Covers the app data layer, the backend plan, contract tests and the backend decision.
Contracts: `docs/api/README.md`. Product: `docs/mvp-spec.md`. Design: `docs/design/README.md`.

---

## 1. App data layer (shared module)

### 1.1 Layers

```
UI (Compose screens)  ──  ViewModels (state + navigation rules)
                               │  domain models only
                         Repositories (one per endpoint)
                               │  DTOs → domain mappers
                         Data sources: Local JSON │ Remote (Ktor) │ Cache
                               │
                         Device store (device-only state)
```

- **Screens and ViewModels never see DTOs or JSON.** They get domain models.
- **Repositories** own the choice of source, the cache fallback and the mapping.
- **Game rules** (`game/ProgressRules`) stay pure and tested; they are the fallback when a payload does not state a value (see 1.4).

### 1.2 DTOs vs domain models

| | Network DTOs | Domain models |
| --- | --- | --- |
| Package | `data.api.dto` | `model` |
| Shape | Exactly the JSON of `docs/api` (field names, nesting, nullability) | What the screens need, named for the app |
| Enums | Kept as `String` (`"in_progress"`), so an unknown value from a newer backend never fails parsing | Kotlin enums (`CountryState`, `DishStatus`, `ContinentId`) |
| Dates | `String` | `kotlinx.datetime.LocalDate` / `Instant` |
| Changes when | The contract changes | The UI changes |

One DTO file per endpoint: `HomeDto`, `SettingsDto`, `PassportDto`, `PassportCountryDto`, `AttemptResultDto`, `ReviewRequestDto`, and `RecipeDto` for the three recipe endpoints. Mappers (`HomeDto.toDomain()` …) live next to the repositories and are unit-tested.

Mapping rules:
- An unknown enum string maps to a safe default and is logged once (country state → derived by the rules, see 1.4; dish status → `not_cooked`; continent → skipped).
- `version` is read but not branched on yet. A breaking contract change bumps it; additive changes do not.

### 1.3 JSON

One shared `ApiJson` instance:

```kotlin
val ApiJson = Json {
    ignoreUnknownKeys = true     // backend may add fields (docs/api rule)
    explicitNulls = true         // "missing optional values are null, not absent"
    coerceInputValues = true     // null for a non-null field with a default → default
}
```

Contract tests also parse with a **strict** instance (`ignoreUnknownKeys = false`) so every field of the golden files is modelled (see 3).

### 1.4 Repositories, one per endpoint

| Repository | Endpoint | Returns |
| --- | --- | --- |
| `HomeRepository` | `GET /home` | `Home` (player XP/level, conquered/total, state per country) |
| `SettingsRepository` | `GET /settings` | `SettingsData` (profile, stats, passport summary, preferences, account) |
| `PassportRepository` | `GET /passport` | `Passport` (summary, continents with their countries) |
| `PassportCountryRepository` | `GET /passport/countries/{code}` | `PassportCountry` (5 dishes with status, best score, photo, date) |
| `AttemptsRepository` | `POST /attempts` | `AttemptResult` (score, breakdown, tip, streak, manual-review state) |
| `ReviewRepository` | `POST /attempts/{id}/review` | `ReviewRequest` outcome: `Requested(reviewId)` or `AlreadyPending` (HTTP 409) |
| `CountryDishesRepository` | `GET /countries/{code}/dishes` | `CountryDishes` (the map panel: state, counts, 5 dishes with status and best score) |
| `DishRepository` | `GET /dishes/{dishId}` | `DishDetail` (the dish with its ingredients, status, best score) |
| `DishStepsRepository` | `GET /dishes/{dishId}/steps` | `DishSteps` (tools, serve text, steps), loaded once when cooking starts |

In `Local` mode the three recipe endpoints are answered by `LocalRecipeSource` from the bundled content files and `SampleProgress`, in the contract's shape. `GameRepository` (bundled content) is read in `Local` mode only; in `Remote` mode the map opens every country of `/home`. Recipe photos load through `data/images/RecipeImages`, with its own HTTP client (never the API client with the token): a missing or failed photo shows the placeholder, and cook mode preloads the next step's photo.

**Payload wins over the rules.** Home mapping for each map country:
1. Country in `countries[]` with a known `state` → that state.
2. Country in `countries[]` with an unknown `state` → `ProgressRules` from `dishesCooked` / `dishesTotal`.
3. Country not in `countries[]` → `Locked`.

`ProgressRules` and their tests stay; they are also what the local simulation of the POST endpoints uses.

### 1.5 Data sources and how a repository chooses

All GET endpoints are "fetch the JSON at a path", so the sources are small and generic:

```kotlin
interface JsonSource { suspend fun get(path: String): String }         // "home", "passport/countries/ITA"

class LocalJsonSource(read: suspend (String) -> String) : JsonSource     // composeResources/files/api/<path>.json
class RemoteJsonSource(client: HttpClient, baseUrl: String) : JsonSource // GET <baseUrl>/<path>
interface JsonCache { suspend fun read(path: String): CachedJson?; suspend fun write(path: String, json: String); suspend fun clear() }
```

`AppConfig.dataMode` decides, once at start-up:

- **`Local`** (default until the backend exists): `LocalJsonSource` only. No cache, no network.
- **`Remote`**: `RemoteJsonSource`. On success the raw JSON is parsed, then written to `JsonCache`. On failure (no network, timeout, 5xx, unparseable body) the repository reads the last cached copy for that path. No cache either → error. The bundled sample JSON is never read in this mode.
- **401**: never falls back. `HttpClientFactory` reports every 401 (GET or POST) to `AppContainer`, which deletes the cached answers of all endpoints and drops the home data in memory. Device-only state (1.9) is kept.

The cache stores **raw JSON**, not DTOs, so a cached copy is re-parsed by the current app version and survives app updates. One file per path under the app's cache directory (`expect fun cacheDir()`), written atomically (temp file + rename).

Repositories return:

```kotlin
sealed interface Loaded<out T> {
    data class Fresh<T>(val value: T) : Loaded<T>                         // local or remote
    data class Stale<T>(val value: T, val savedAt: Instant) : Loaded<T>   // remote failed, cache used
    data class Failed(val error: DataError) : Loaded<Nothing>
}
sealed interface DataError { Offline; Timeout; Http(code); Unauthorized; Parse(message) }
```

POST endpoints have no cache fallback (a score cannot be replayed from cache): they return the result or a `DataError`.
In `Local` mode the POSTs are simulated by `LocalAttemptsSource` / `LocalReviewSource`: a sample attempt result for the given dish, and the one-pending-review rule (a request while one is pending → `AlreadyPending`). The pending review is kept in the device store so the simulation survives restarts; a debug action clears it.

**Freshness:** each screen loads its endpoint when it opens (map: on start and when returning from a score). After a successful `POST /attempts` or review request, the ViewModel reloads home. No background sync in the MVP.

**Offline UI:** `Stale` data is shown as normal (a small "offline" hint is not designed: stub). `Failed` (nothing cached, or a 401) shows a minimal retry state on the map, settings and passport screens, also when older data was on screen (not designed: stub, plain text + Retry). The map then draws no country states and the top bar no stats; the settings button stays.

### 1.6 Ktor client

- `ktor-client-core`, `ktor-client-content-negotiation`, `ktor-serialization-kotlinx-json`; engines `ktor-client-okhttp` (androidMain) and `ktor-client-darwin` (iosMain).
- Built in one place, `HttpClientFactory.create(config, tokens)`: `defaultRequest { url(baseUrl) }`, JSON content negotiation with `ApiJson`, timeouts (connect 10 s, request 20 s; 60 s for `POST /attempts` because of AI scoring), `expectSuccess = true` so non-2xx becomes an exception the source maps to `DataError`, `User-Agent: Mikhuy/<version> (<platform>)`, `X-Time-Zone: <IANA id>` from `TimeZone.currentSystemDefault()` (kotlinx-datetime) on every request, `Accept-Language` from preferences later.
- Tests use Ktor `MockEngine`: success, 5xx, timeout, malformed JSON, 409.

**Base URL:** `AppConfig(dataMode, apiBaseUrl)` is created by each app shell and passed into the shared `App()`.
- Android: `BuildConfig.API_BASE_URL`, `BuildConfig.DATA_MODE` and `BuildConfig.API_TOKEN`, read from `local.properties` (`mikhuy.apiBaseUrl`, `mikhuy.dataMode`, `mikhuy.apiToken`). Debug builds default the base URL to staging (`https://mikhuy-staging.onrender.com/api/v1/`); the token exists in debug builds only.
- iOS: keys `MikhuyApiBaseUrl`, `MikhuyDataMode` and `MikhuyApiToken` in `Info.plist`, filled from `iosApp/Configuration/Config.xcconfig` for the Debug configuration only. The token goes in `Secrets.xcconfig` (gitignored; copy `Secrets.example.xcconfig`).
- Google client ID: `mikhuy.googleWebClientId` in `gradle.properties` (public, committed) or `local.properties`. It is the backend's client ID of type "Web application".
- No data mode set: `Remote` when a token is configured or players can sign in (a base URL and a Google client ID), otherwise `Local` (`DataMode.resolve`). Release builds have no base URL yet and stay on local data.
- `Remote` with an empty base URL stays `Remote`: a warning is logged and every request fails.
- Debug builds: Settings → Developer stores a pasted token on the device (`debug.apiToken`), which wins over the build's token. Saving or clearing it deletes the API cache and starts the app again with a new `AppContainer`. Release builds neither show nor read it.
- A leading `Token ` or `Bearer ` in a configured or pasted token is removed (`normalizeApiToken`).
- Debug builds log under `MikhuyHttp` whether a token is set; the log shows `Authorization: Bearer ****<last 4>`, and tokens in JSON bodies are masked the same way.

### 1.7 Session and tokens

Contract: `docs/api/AUTH.md`. `AuthRepository` (`data/auth`) owns the session and implements the only interface that requests know:

```kotlin
interface AuthTokens {                                  // AuthRepository, StaticAuthTokens (debug token), NoAuthTokens
    suspend fun current(): BearerTokens?
    suspend fun refresh(rejected: BearerTokens?): BearerTokens?   // null → signed out; throws → not now
}
```

- `HttpClientFactory` installs Ktor's `Auth { bearer { … } }` with `sendWithoutRequest { true }` and `cacheTokens = false`, so signing in or out counts from the next request on. Use this client for the API only, never for photos or other hosts. `tokens = null` gives the client of `AuthApi`, without bearer auth: a 401 from `/auth/*` never starts a refresh.
- **Refresh:** one at a time; a call whose token was already replaced just retries with the new one. It cannot be cancelled, because a refresh token works once: a screen that closes must not lose the new one.
- **End of the session:** only a 401 from `/auth/refresh`. The tokens and the API cache are deleted, and `sessionExpired` opens the login screen. Every other failure (offline, 429, 5xx) is thrown and handled like any failed call, so cached data stays visible.
- **Storage:** `SecureStore`. Android: AES-GCM with an Android Keystore key (`KeystoreSecureStore`; `EncryptedSharedPreferences` is deprecated), in a file excluded from backups. iOS: Keychain, this device only, cleared on the first start of a new installation.
- **Google ID token:** `rememberGoogleSignIn` (`expect`/`actual`). Android: Credential Manager. iOS: a stub until the Google Sign-In SDK is added.
- **Debug API token** (1.6): when set, `AppContainer.auth` is null, `StaticAuthTokens` is used and the login never shows. A stored session is kept for when the token is cleared.

### 1.8 Dependency injection

Manual constructor injection with one composition root, no DI library:

```kotlin
class AppContainer(config: AppConfig, platform: PlatformServices) {
    val deviceStore = DeviceStore(platform.settings)
    private val http by lazy { HttpClientFactory.create(config, NoAuthTokens) }
    private val getSource: JsonSource = when (config.dataMode) { Local -> LocalJsonSource(...); Remote -> RemoteJsonSource(http, config.apiBaseUrl) }
    val home = HomeRepository(getSource, cacheFor(config))
    val settings = SettingsRepository(...)
    // passport, passportCountry, attempts, review, game (content)
}
```

`App(config)` builds the container once and passes repositories into ViewModel factories (`viewModel { AppViewModel(container.home, …) }`). Tests construct repositories with fakes directly. With ~8 dependencies a library adds more than it saves; revisit (Koin) if the graph grows past what fits on one screen.

### 1.9 Device-only state

`DeviceStore`, a thin typed wrapper over a key-value store (`com.russhwolf:multiplatform-settings`: `SharedPreferences` on Android, `NSUserDefaults` on iOS):

| Key | Value | Notes |
| --- | --- | --- |
| `passport.lastContinent` | continent id | Default `south-america` |
| `prefs.pending.*` | local preference changes | Until `PATCH /settings/preferences` exists; overlaid on the settings payload |
| `local.pendingReview` | review id, attempt id, dish, date | `Local` mode simulation only |
| `auth.lastProvider` | `google` or `apple` | "Last used" tag; kept after signing out. The tokens are not here (1.7) |
| `debug.*` | debug switches | Debug builds only |

Device state is never sent to the backend and never cached as an API response. The API cache (1.5) is separate and can be wiped without losing it.

### 1.10 Package layout

```
shared/src/commonMain/kotlin/com/crazyapps/mikhuy/
  config/     AppConfig, DataMode
  di/         AppContainer
  data/
    api/      ApiJson, HttpClientFactory, AuthTokens, dto/
    source/   JsonSource, LocalJsonSource, RemoteJsonSource, JsonCache, Local*Source (POST simulations)
    repo/     one repository + mapper per endpoint
    device/   DeviceStore
    auth/     AuthRepository, AuthApi, SecureStore, GoogleSignIn
    content/  (existing) recipe content
  model/      domain models
  game/       rules (unchanged)
shared/src/commonMain/composeResources/files/api/
  home.json, settings.json, passport.json, passport/countries/{PER,MEX,ITA,CZE,JPN}.json, attempt-result.json
```

The local JSON files have the contract's shape and are consistent with the 5 bundled countries and `SampleProgress` (Peru 5/5, Mexico 3/5, Italy 2/5 with a 42 risotto, Czech Republic 4/5, Japan 1/5: 15 dishes, average 80, best 91). A test checks that consistency (see 3).

---

## 2. Backend plan

Django + Django REST Framework + PostgreSQL, in `backend/` of this repository. Nothing is built in this milestone.

### 2.1 Layout

```
backend/
  pyproject.toml          # uv or pip-tools; Python 3.12+, Django 5.x, DRF, psycopg, django-storages, boto3, PyJWT, google-auth, pytest-django
  mikhuy/                 # settings (base/dev/prod via env vars), urls, wsgi/asgi
  accounts/               # Player, identities, sign-in, preferences
  content/                # Continent, Country, Dish, Ingredient, Step, Tool, ReferencePhoto, Pack
  game/                   # Attempt, DishProgress, ManualReview, Streak; scoring; XP stub
  api/                    # one view + serializer per endpoint in docs/api
  tests/contract/         # golden-file tests (section 3)
  Dockerfile
```

### 2.2 Models

| Model | Key fields | Notes |
| --- | --- | --- |
| `Player` | Django user (custom `AbstractUser`, no password login), `public_id` (`u_0001`), `display_name`, `avatar_url`, `home_country` (FK, null), `profile_visibility`, `plan` (`free`/`premium`), `unlocked_packs` (M2M), `xp`, `level`, `time_zone` (IANA id, updated from `X-Time-Zone`) | Entitlement fields from the spec exist from day one |
| `SocialIdentity` | `player`, `provider` (`google`/`apple`), `subject` (the provider's `sub`), `email` | Unique `(provider, subject)`. Lets one player link both providers later |
| `Preferences` | one-to-one `Player`: `language`, `units`, `default_servings`, `diet` (array), `cooking_reminders` | |
| `Continent` | `id` (`south-america`), `name`, `order` | Antarctica not created |
| `Country` | `code` (ISO alpha-3, PK), `name`, `continent`, `pack`, `published` | Only published countries with 5 dishes appear in payloads |
| `Dish` | `id` (`per-ceviche`), `country`, `order`, `name`, `local_name`, `difficulty`, `minutes`, `servings`, `about`, `history`, `diet_tags`, `pack`, `version` | |
| `Ingredient` | `dish`, `id` (stable within dish), `order`, amount, unit, name, substitute | Ids referenced by steps |
| `Step` | `dish`, `order`, `text`, `tip`, `image`, `video`, `ingredients` (M2M to `Ingredient` through `StepIngredient`, which keeps the step's own order) | Plus `Tool` rows per dish |
| `ReferencePhoto` | `dish`, image | For the AI and for recipe QA |
| `Attempt` | `public_id` (`att_0042`), `player`, `dish`, `photo` (storage key), `photo_hash`, `ai_score`, `breakdown` (JSON), `compliment`, `tip`, `final_score` (AI score, or the reviewer's verdict), `ai_model`, `created_at`, `local_date` (date of `created_at` in the player's time zone at that moment) | `counts` = `final_score >= 50`, computed |
| `DishProgress` | `player`, `dish`, `best_attempt`, `best_score`, `cooked_at` | Denormalised best result per dish; updated on each attempt and each review verdict. Home and passport read only this |
| `ManualReview` | `public_id` (`rev_0007`), `attempt` (one-to-one), `player`, `status` (`pending`/`approved`/`rejected`), `verdict_score`, `reviewer` (staff FK), `requested_at`, `decided_at` | `UniqueConstraint(fields=["player"], condition=Q(status="pending"))`: one pending review per player, enforced by the database |
| `Streak` | one-to-one `Player`: `weeks`, `last_week` (the Sunday that starts the last week with an attempt) | Weeks run Sunday–Saturday, from `Attempt.local_date`. Updated on each attempt. Read as 0 when `last_week` is older than the previous week in the player's current time zone |
| `ScoringUsage` | `player`, `date` (local), `count` (every AI call), `scorings` (saved scores), `retakes` | Daily, for the limits; the spec's monthly count is the sum of the days |
| `ScoringReservation` | `player`, `date`, `created_at` | A photo that is with the AI now; holds a place in the daily limits, expires after 3 minutes |
| `Pack` | `id`, `name`, `free` | All free in the MVP |

The passport-country `status` is derived: `cooked` if `best_score >= 50`, `tried` if attempted below 50, `not_cooked` otherwise. The passing score (50) is one setting, like `ProgressRules.PASSING_SCORE` in the app.

### 2.3 Views: one per endpoint

| View | Route | Notes |
| --- | --- | --- |
| `HomeView` | `GET /home` | One query over `DishProgress` grouped by country |
| `SettingsView` | `GET /settings` | Later `PATCH /settings/preferences` |
| `PassportView` | `GET /passport` | Continents in display order; countries with progress first, then A–Z |
| `PassportCountryView` | `GET /passport/countries/{code}` | Dishes cooked → tried → not cooked; `photoUrl` is a short-lived signed URL |
| `AttemptCreateView` | `POST /attempts` | Multipart `dishId` + `photo`. Stores the photo, scores it, updates `DishProgress`, `Streak`, `ScoringUsage`; returns `attempt-result.json` |
| `ReviewRequestView` | `POST /attempts/{attemptId}/review` | `201 { reviewId, status: "pending" }`, or `409` when the player already has one pending (the `IntegrityError` from the constraint maps to 409) |

Serializers are written per payload (not `ModelSerializer` dumps), so the JSON is exactly the contract: camelCase keys, `null` for missing optionals, dates as ISO 8601, `version` on every payload. All endpoints require authentication; `/api/v1/` prefix in the URL config, with the paths of `docs/api` below it.

Later content endpoints (`GET /countries`, `/countries/{code}/dishes`, `/dishes/{id}/steps`) return the shape of today's bundled content files. A `manage.py import_content` command seeds the database from `shared/src/commonMain/composeResources/files/content`, so the 25 sample recipes are not typed in twice. After that the database is the source of truth: `export_content` and `import_content --from <folder> --overwrite` take content out and back in the same format (`backend/README.md`, "Editing content in files").

### 2.4 Django admin

- **Recipe content:** Country admin with Dish inline; Dish admin with Ingredient, Step and ReferencePhoto inlines, ordering, `published` toggle, preview of the step JSON.
- **Manual review queue:** `ManualReview` list filtered to `pending`, oldest first, with the photo thumbnail, the dish's reference photo, AI score and breakdown side by side. Actions "Approve with score…" / "Reject" set `verdict_score`, `status`, `reviewer`, `decided_at`, then update `Attempt.final_score` and `DishProgress` in one transaction. How the player is told is not designed (open decision): no notification is sent.
- Staff accounts only, behind the admin's own login (+ 2FA via `django-otp` before launch).

### 2.5 Photo storage

- S3-compatible bucket through `django-storages` (Cloudflare R2, Backblaze B2, Hetzner Object Storage or AWS S3; the code does not change between them).
- Chosen: Cloudflare R2, with two buckets. Setup and commands: `backend/README.md`, "Images".
- Private bucket for the players' photos. Keys `attempts/<player public id>/<attempt id>.jpg`. The API returns pre-signed GET URLs valid ~1 hour.
- Public bucket for the recipe photos. Keys `content/<country code>/<dish id>/<name>-<content hash>.webp`: a new photo gets a new URL, so each URL is cached forever.
- The app resizes to ~1600 px and JPEG-compresses before upload, so a multipart upload straight to the backend is fine for the MVP (the backend needs the bytes for the AI call anyway). Pre-signed direct uploads are an option if upload traffic grows.
- `photo_hash` (perceptual hash) to reject duplicate photos, as the spec's anti-cheating note asks. Checked before each AI call, against the scored photos of all players.
- Account deletion deletes the player's photos (GDPR, store rules).

### 2.6 Sign-in with Google and Apple

1. The app runs the native sign-in (Credential Manager on Android, `AuthenticationServices` on iOS) and gets an **ID token** (JWT).
2. `POST /auth/google` or `POST /auth/apple` with that token (new contract, to be added to `docs/api` when login is designed).
3. The server verifies the token: signature against the provider's published keys (Google: `google-auth`; Apple: `PyJWT` with Apple's JWKS), `iss`, `aud` = our client ids, `exp`, and the nonce for Apple.
4. It finds or creates the `Player` by `(provider, sub)` and returns our own tokens: short-lived access JWT + refresh token (`djangorestframework-simplejwt`, refresh rotation and blacklist).
5. The app stores them behind `AuthTokens` (1.7).

The provider's token is never used as our session token, and the app never decides identity on its own. iOS requires Sign in with Apple when Google sign-in is offered, so both ship together. Email sign-in (in the spec) can be added as a third provider on the same model.

### 2.7 AI scoring

Runs **only on the backend**, inside `POST /attempts`, behind one interface:

```python
class Scorer(Protocol):
    def score(self, photo: bytes, dish: Dish, references: list[ReferencePhoto]) -> ScoreResult: ...
```

- `FakeScorer` for development and tests (deterministic scores).
- `ClaudeScorer` (`SCORER=claude`) sends Claude the photo, up to 2 reference photos (or else the dish's main image) and the dish text, and gets a verdict, the three parts, a compliment and a tip as structured JSON. Our code computes the score. The model is a setting (`SCORING_MODEL`); the API key lives only in the server environment.
- Synchronous in the request for the MVP (expected a few seconds), with a timeout of 25 s and one retry. No database transaction is open during the call. If scoring time or volume grows: a task queue (Celery/RQ + Redis) and a pollable attempt status.
- `ScoringUsage` counts every call. Two daily limits are checked before it: scored photos (by plan) and retakes. A short transaction locks the player, checks both and makes a `ScoringReservation`, so simultaneous uploads cannot pass a limit together.
- A photo that is not food, clearly another dish, not a real dish or a duplicate gets `422 retake_needed` instead of a score. Errors and limits: `docs/api/README.md`, `POST /attempts`.

### 2.8 Hosting options

| Option | What | Fits when |
| --- | --- | --- |
| **PaaS** (Render, Railway, Fly.io) + managed Postgres | Docker image deployed from Git, TLS included | Recommended for the MVP: least operations, low fixed cost, easy rollbacks |
| Google Cloud Run + Cloud SQL | Containers that scale to zero | If we want Google's ecosystem (also Firebase tools for app distribution and crash reports) |
| VPS (Hetzner, DigitalOcean) + Docker Compose (Django, Postgres, Caddy) | Cheapest, full control | When someone on the team is happy to own backups, updates and monitoring |
| AWS (ECS/App Runner + RDS + S3) | Most flexible | Later, if scale or compliance needs it |

In all cases: an EU region (GDPR), daily database backups with a tested restore, HTTPS only (iOS App Transport Security), Sentry (or similar) for errors, and separate `staging` and `production` environments with their own buckets.

---

## 3. Contract tests: `docs/api` files are the golden files

The example JSON in `docs/api` is the single source of truth for the shape of each payload. Both sides test against the same files, so they cannot drift apart without a red test.

### 3.1 App (shared module, `commonTest`, runs on Android and iOS)

- A Gradle task generates `ContractFixtures.kt` (one string constant per file in `docs/api`) into a generated `commonTest` source folder. No copies of the files exist in the repo, and the tests run unchanged on every target, including iOS native where reading the repo's files at test time is awkward.
- For each golden file:
  1. It parses with the **production** `ApiJson` (lenient).
  2. It parses with a **strict** `Json` (`ignoreUnknownKeys = false`): fails if the golden file has a field the DTO does not model, so new contract fields are noticed.
  3. Mapping to domain gives the expected values (e.g. `home.json`: Peru conquered, FRA not started, a map country absent from the list is locked; `ScoreLowPending` state from `attempt-result.json`).
- The same golden files with an extra unknown field added and an unknown enum value still parse (forward compatibility).
- **Local sample files** (`composeResources/files/api`) parse with the strict instance too, and are checked for consistency with the bundled content and `SampleProgress` (same countries, same dish counts, `countries[]` size equals `total`, passport continents match `countries.json`).

### 3.2 Backend (pytest, later)

- `tests/contract/` builds, with factories, the database scenario each golden file describes (Peru conquered, Mexico 3/5 …), calls the view as an authenticated player and compares the response with the golden file:
  - **Exact equality** where the example is a complete payload: `settings.json`, `passport-country-ITA.json`, `attempt-result.json` (with a `FakeScorer` returning the example's numbers).
  - **Shape equality** (same keys at every level, same JSON types, same nullability) plus the listed values for `home.json` and `passport.json`, whose examples list only a few countries while `total` counts 30 (the README says real payloads list every country, so exact equality is impossible there).
- A helper `assert_matches_contract(response, "home.json")` reads the file from `../docs/api`.

### 3.3 Changing a contract

1. Edit the example file and `docs/api/README.md` in the same commit.
2. Both test suites go red until the app DTOs and the backend serializers follow.
3. Additive change: no version bump. Breaking change (rename, type change, removal): bump `version` and keep the old shape served until the app versions that need it are gone.

CI (GitHub Actions, later): on any PR touching `docs/api`, `shared/` or `backend/`, run both suites.

---

## 4. Decision record: Django instead of Firebase

**Decision (2026-12-06):** the backend is Django + DRF + PostgreSQL, self-hosted on a PaaS, in this repository.

**Context.** The game's data is relational (continents → countries → dishes → attempts → best scores per player), the screens need aggregated payloads (home, passport), several rules must be enforced on the server (best score, one pending review per player, weekly streak, XP later, usage counters), AI scoring must run on a server with a secret key, and recipe content and manual reviews need an admin tool.

**Why Django**
- **Relational data and aggregation fit SQL.** Passport sorting, per-continent totals and "one pending review per player" are a query and a database constraint. In Firestore they become denormalised documents kept in sync by hand.
- **Server logic is needed anyway.** Scoring, review verdicts, streaks and entitlements would be Cloud Functions in Firebase; at that point we run server code in either case, and Django keeps it in one codebase with one test suite.
- **Django admin for free:** recipe editing and the manual review queue with no custom tool to build.
- **Our REST contracts stay the boundary.** The app talks HTTP + JSON through Ktor from shared Kotlin. Firebase has no official Kotlin Multiplatform SDK (only third-party wrappers), and its client SDKs would bypass the `docs/api` contracts.
- **Predictable cost and no lock-in.** Plain Postgres and S3-compatible storage move between hosts; Firestore bills per document read, which the map and passport screens would multiply.

**What we give up**
- We operate a server: deployments, backups, monitoring, security updates.
- We build sign-in verification and token handling ourselves (section 2.6) instead of Firebase Auth.
- No realtime sync out of the box.
- The backend is Python while the app team writes Kotlin. (A Kotlin backend with Ktor server would let DTOs be shared; Django was preferred for its admin and maturity, and the golden-file tests replace shared DTOs.)

Firebase can still be used for things that are not the backend: App Distribution, Crashlytics, and Cloud Messaging for push notifications.

**Revisit if**
- Realtime features (live rivalry, duels) become central and polling is not enough.
- Nobody on the team can own server operations, or operations take noticeable time every week.
- Hosting cost or scaling effort grows beyond what a managed Firebase setup would cost at the same usage.
- An official Firebase Kotlin Multiplatform SDK appears and the app needs offline-first sync.

---

## 5. Open items found while writing this

Not guessed; listed for a decision.

1. **Retake response** (not food / wrong dish): decided for the backend, `422 retake_needed` (2.7). How the app shows it is not designed yet.
2. **AI model/provider** for scoring: decided, Claude (2.7).
3. **Hosting provider** (2.8 recommends a PaaS in an EU region).
4. **Apple sign-in on Android** needs a callback endpoint that Apple posts to; not in `docs/api/AUTH.md` yet.
5. Already open in the design README and kept as stubs: XP/level rules, success screen, "Review requested" confirmation, how the review verdict reaches the player, offline/error states.

### Decided 2026-12-06

- Score popup debug entry: in debug builds, "Take photo" on the cooking finish screen opens a score picker (0-100) and sends the chosen score: `POST /attempts` with `simulatedScore` in `Remote` mode (the backend needs `ALLOW_SIMULATED_SCORE=True`), the local simulation in `Local` mode. Release builds have no picker (`AppContainer.simulatedAttempts` is null).
- Local sample data uses XP 95 and level 2 (the contract example), replacing 1,240 / level 4 from the mockups.
- A country listed in home.json without recipe content in the app is drawn with the payload's state, but tapping it shows the "Coming soon" hint.

- Weeks for the streak run **Sunday–Saturday** in the **player's time zone**. The app sends its IANA zone in `X-Time-Zone` on every request; the backend dates each attempt in that zone when it arrives (`Attempt.local_date`), so travelling or changing the zone later never rewrites past weeks. Why not UTC: a Saturday 8 pm dinner in Lima is Sunday 01:00 UTC and would land in the next week.
