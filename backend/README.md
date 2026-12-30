# Mikhuy backend

Django 5.2, Django REST Framework and PostgreSQL 16. Plan: `docs/architecture.md`, section 2. Contract: `docs/api`.

## Run it locally

With Docker, from `backend/`:

```sh
docker compose up --build
docker compose exec web python manage.py seed_demo
```

Without Docker for the web service (needs [uv](https://docs.astral.sh/uv/) and a PostgreSQL 16):

```sh
cp .env.example .env
docker compose up -d db        # or point DATABASE_URL in .env at your own PostgreSQL
uv sync
uv run manage.py migrate
uv run manage.py seed_demo
uv run manage.py runserver
```

- **Demo data:** `seed_demo` imports the recipes if needed, creates the player of `docs/api` and prints its API token. Run it again to reset that player. France gets placeholder dishes, because it has no recipes yet.
- **Recipes only:** `manage.py import_content` adds the app's bundled recipes that the database does not have. It never changes existing ones, see [Editing content in files](#editing-content-in-files).
- **Admin:** `manage.py createsuperuser`, then http://localhost:8000/admin/. Manual reviews are under Game.
- **Swagger:** http://localhost:8000/api/docs/ . Press Authorize and enter `Token <the printed token>`. ReDoc is at `/api/redoc/`, the schema at `/api/schema/`.
- **Token for another player:** `manage.py drf_create_token <username>`.
- **Development tokens:** these tokens work only with `ALLOW_DEV_TOKENS=True`, as `Authorization: Token <token>` or `Authorization: Bearer <token>` (what the app sends). For a debug app build, put the token in `local.properties` (`mikhuy.apiToken=<token>`) or in `iosApp/Configuration/Secrets.xcconfig`.

```sh
curl -H "Authorization: Token <token>" -H "X-Time-Zone: America/Lima" http://localhost:8000/api/v1/home
curl -H "Authorization: Token <token>" -F dishId=mex-pozole-rojo -F photo=@dish.jpg http://localhost:8000/api/v1/attempts
```

## Sign-in

`POST /api/v1/auth/google`, `/auth/apple`, `/auth/refresh` and `/auth/logout`. Contract: `docs/api/AUTH.md`.

- **Client IDs:** `GOOGLE_CLIENT_IDS` is the Web client ID. `APPLE_CLIENT_IDS` is the iOS bundle ID and the Services ID. While a list is empty, sign-in with that provider answers 401 and the log says why.
- **Apple nonce:** the app sends the raw nonce here, and its SHA-256 as lowercase hex to Apple.
- **Tokens:** signed with `JWT_SIGNING_KEY`. Changing it signs everyone out. Generate one with `python -c "import secrets; print(secrets.token_urlsafe(64))"`.
- **Beyond the contract:** 503 `provider_unavailable` when Google's or Apple's keys cannot be fetched, and 429 above 20 requests a minute per IP address (counted in each server process). Neither means the session has ended.
- **Cleanup:** `manage.py flushexpiredtokens` deletes expired refresh tokens from the database. Run it daily.

## Images

Two storages, set up in `mikhuy/settings.py`: `content` for the recipe photos (public) and `attempts` for the players' photos (private, signed URLs that work for an hour). With `R2_ACCESS_KEY_ID` set they are two Cloudflare R2 buckets, and the other `R2_*` variables of `.env.example` are required too. Without it they are the folders `media/content` and `media/attempts`.

- **Uploading:** on the dish and step pages of the admin, or many at once with `import_images`. Both turn the photo upright, resize it to at most 1600 px, convert it to WebP and remove its metadata. The limit is 15 MB. HEIC photos are refused: export them as JPEG.
- **`manage.py check_r2`:** saves, reads, fetches and deletes a test file in both buckets, and checks that `attempts` refuses unsigned URLs.
  - `NoSuchBucket` although the bucket exists: buckets in the EU jurisdiction need the endpoint `https://<account id>.eu.r2.cloudflarestorage.com`.
  - `CERTIFICATE_VERIFY_FAILED`: an antivirus such as Norton is probably scanning HTTPS with its own certificate. Exclude the R2 hosts there, or point `AWS_CA_BUNDLE` and `REQUESTS_CA_BUNDLE` at a file that also contains its root certificate. Do not turn verification off.
- **`manage.py import_images <folder> [--dry-run]`:** uploads `<dishId>.jpg`, `<dishId>-step-<n>.jpg` and `<dishId>-ref-<n>.jpg` (also `.png` and `.webp`). It replaces current photos, skips unchanged ones (also those of `export_images`), and lists the files it cannot place. `<n>` counts from 1 in the order of the dish page.
- **`manage.py clean_images [--delete]`:** a replaced photo stays in the bucket, because apps may still show its old URL. This lists the unused ones, and deletes them with `--delete`. It only looks at its own database: **never use `--delete` on a bucket that another environment also uses.** Give staging, production and local development their own buckets.
- Step videos are not on R2 yet: they use the local disk.

## AI scoring

`SCORER=fake` (the default) gives scores without AI. `SCORER=claude` sends the photo to Claude and is paid per call; it needs `ANTHROPIC_API_KEY`, and the server does not start without it. `SCORING_MODEL` chooses the model.

- **Instructions:** `game/scoring_instructions.py`. Raise `INSTRUCTIONS_VERSION` with every change.
- **Limits per player and local day:** `SCORING_DAILY_LIMIT_FREE`, `SCORING_DAILY_LIMIT_PREMIUM` and `RETAKE_LIMIT_PER_DAY`. They and the duplicate check also apply with `SCORER=fake`, but not to `simulatedScore`. The plan of a player is set in the admin.
- **Usage:** `ScoringUsage` has a row per player and local day: `count` (every AI call, also retakes and errors), `scorings` and `retakes`. Each call also logs a line `AI scoring:` with the model, tokens, duration and verdict. Photos and the key are never logged.
- **Duplicates:** only photos scored since `photo_hash` is filled are recognised.
- **`manage.py evaluate_scorer <folder> --models a,b,c --repeat 2`:** compares models with your own scores. The folder has the photos and `photos.csv`:

  ```csv
  file,dish_id,expected_verdict,my_score
  carbonara-1.jpg,ita-carbonara,ok,75
  cat.jpg,ita-carbonara,not_food,
  ```

  It prints the number of paid calls and asks first, then writes `results-<time>.csv` in the folder. It takes the dishes and reference photos from the database, and saves no attempts. Keep the folder out of the repository.

## Editing content in files

The database is the source of truth for recipes. The files bundled with the app are only for its Local mode, the tests and a new database. To edit content in files, export it, edit it, and import it again:

```sh
uv run manage.py export_content --out ../../content-export
uv run manage.py export_images --out ../../photos-export
uv run manage.py import_content --from ../../content-export --overwrite --dry-run
uv run manage.py import_content --from ../../content-export --overwrite
uv run manage.py import_images ../../photos-export
```

- All four take `--country ITA` and `--dish ita-carbonara`. The two imports take `--dry-run`.
- **Check the first lines of the output:** the database host, and for images the bucket. `DATABASE_URL` and the `R2_*` variables must belong to the same environment. Imports ask before writing to a host other than localhost, unless `--yes` is given.
- **`import_content`** only adds what is missing. With `--overwrite` it also updates existing content, and removes the steps, ingredients and tools that are no longer in the file: `--dry-run` lists them as `REMOVE`. It never deletes a dish or a photo. All files are checked first, and one mistake changes nothing.
- **Optional keys:** fields that the bundled files do not have, such as `published`, `order` or `localName`. A missing key leaves the value as it is. The order of dishes is their `order`, not their place in the file.
- **Do not change ids:** a dish `id` or ingredient `id` that is not in the database is a new one.
- **Photos:** `image` is `null` for a photo uploaded to the storage; `export_images` has the file. Uploaded step videos are not exported.
- Exports refuse to write over existing files. Keep them out of the repository.

## Tests and checks

They never use R2 or the paid AI (`tests/settings.py`). They need the PostgreSQL of `DATABASE_URL`, and `DJANGO_DEBUG=True` as in `.env.example`.

```sh
uv run pytest
uv run ruff check . && uv run ruff format --check .
uv run manage.py spectacular --validate --fail-on-warn --file schema.tmp.yml
```

`tests/contract` compares every endpoint with the files in `docs/api`. After changing one of those files, update `api/serializers.py`, `api/payloads.py` and `api/examples.py`.

## Where things are

| Folder | What |
| --- | --- |
| `accounts` | Player (the user model), identities, preferences, public ids |
| `content` | Countries, dishes and recipes, export and import (`recipe_files.py` is the file format) |
| `game` | Attempts, progress, reviews, streak, scoring. All changes go through `services.py` |
| `api` | Endpoints: `serializers.py` is the JSON shape, `payloads.py` fills it |

A country is in the app when it is published and has exactly 5 published dishes (the "in the app" column in the admin). The ingredients of a step, in order, are edited on the step's own page: press Change next to the step on the dish page.

## Deploying

Build `Dockerfile` with `backend/` as the context, set the variables of `.env.example` with real values and `DJANGO_DEBUG=False`, and run `python manage.py migrate` on each release.

- `JWT_SIGNING_KEY` is required: without it the server does not start.
- `ALLOW_DEV_TOKENS`: `True` on staging to keep `seed_demo` tokens working, `False` in production.
- `SCORER=claude` and `ANTHROPIC_API_KEY` turn on the real AI scoring.
- `ALLOW_SIMULATED_SCORE`: `True` on staging to let testers send `simulatedScore` in `POST /attempts`, `False` in production. These attempts have the AI model `simulated`: filter and delete them in the admin, under Game > Attempts. Deleting them corrects the dish progress, but not the weekly streak.
- `DJANGO_ALLOWED_HOSTS` must include the host name that the platform's health check sends to `/healthz`.
- The image has no recipe files. Run `import_content` from a checkout with `DATABASE_URL` pointing at the target database.
- Set the `R2_*` variables, then run `check_r2`. Without them, photos are saved on the local disk, which most platforms erase on each deploy and which is not served when `DJANGO_DEBUG=False`.
