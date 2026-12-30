"""Settings for every environment. Anything that differs comes from environment variables."""

import mimetypes
import os
from datetime import timedelta
from pathlib import Path

import environ
import sentry_sdk
from django.core.exceptions import ImproperlyConfigured

BASE_DIR = Path(__file__).resolve().parent.parent

env = environ.Env()
environ.Env.read_env(BASE_DIR / ".env")  # Local development only; real variables win.

SECRET_KEY = env("DJANGO_SECRET_KEY")
DEBUG = env.bool("DJANGO_DEBUG", default=False)
ALLOWED_HOSTS = env.list("DJANGO_ALLOWED_HOSTS", default=[])
CSRF_TRUSTED_ORIGINS = env.list("CSRF_TRUSTED_ORIGINS", default=[])
DATABASES = {"default": env.db("DATABASE_URL")}

# Sign-in (docs/api/AUTH.md). The key signs the players' tokens: changing it signs everyone out.
JWT_SIGNING_KEY = env("JWT_SIGNING_KEY")
GOOGLE_CLIENT_IDS = env.list("GOOGLE_CLIENT_IDS", default=[])
APPLE_CLIENT_IDS = env.list("APPLE_CLIENT_IDS", default=[])
# Accept the tokens of `seed_demo` and `drf_create_token`, which never expire. Off in production.
ALLOW_DEV_TOKENS = env.bool("ALLOW_DEV_TOKENS", default=False)

# Mikhuy
ADMIN_PATH = env("DJANGO_ADMIN_PATH", default="admin/").strip("/") + "/"
DOCS_PUBLIC = env.bool("DOCS_PUBLIC", default=False)
# AI scoring (docs/architecture.md 2.7): "fake" or "claude".
SCORER = env("SCORER", default="fake")
SCORING_MODEL = env("SCORING_MODEL", default="claude-opus-5-6")
ANTHROPIC_API_KEY = env("ANTHROPIC_API_KEY", default="")
if SCORER not in ("fake", "claude"):
    raise ImproperlyConfigured(f'SCORER must be "fake" or "claude", not {SCORER!r}.')
if SCORER == "claude" and not ANTHROPIC_API_KEY:
    raise ImproperlyConfigured("SCORER=claude needs ANTHROPIC_API_KEY.")
# Per player and local day. Only a saved score counts for the first two.
SCORING_DAILY_LIMIT_FREE = env.int("SCORING_DAILY_LIMIT_FREE", default=1)
SCORING_DAILY_LIMIT_PREMIUM = env.int("SCORING_DAILY_LIMIT_PREMIUM", default=5)
RETAKE_LIMIT_PER_DAY = env.int("RETAKE_LIMIT_PER_DAY", default=3)
# Testers may choose the score of an attempt (`simulatedScore`). Off in production.
ALLOW_SIMULATED_SCORE = env.bool("ALLOW_SIMULATED_SCORE", default=False)
PASSING_SCORE = 50
DISHES_PER_COUNTRY = 5
MAX_PHOTO_BYTES = 10 * 1024 * 1024
MAX_CONTENT_IMAGE_BYTES = 15 * 1024 * 1024  # Recipe photos, uploaded by staff.
# Bundled recipes of the app, read by `manage.py import_content`.
CONTENT_DIR = BASE_DIR.parent / "shared/src/commonMain/composeResources/files/content"

INSTALLED_APPS = [
    "django.contrib.admin",
    "django.contrib.auth",
    "django.contrib.contenttypes",
    "django.contrib.sessions",
    "django.contrib.messages",
    "whitenoise.runserver_nostatic",
    "django.contrib.staticfiles",
    "rest_framework",
    "rest_framework.authtoken",
    "rest_framework_simplejwt.token_blacklist",
    "drf_spectacular",
    "drf_spectacular_sidecar",
    "accounts",
    "content",
    "game",
    "api",
]

MIDDLEWARE = [
    "django.middleware.security.SecurityMiddleware",
    "whitenoise.middleware.WhiteNoiseMiddleware",
    "django.contrib.sessions.middleware.SessionMiddleware",
    "django.middleware.common.CommonMiddleware",
    "django.middleware.csrf.CsrfViewMiddleware",
    "django.contrib.auth.middleware.AuthenticationMiddleware",
    "django.contrib.messages.middleware.MessageMiddleware",
    "django.middleware.clickjacking.XFrameOptionsMiddleware",
    "api.middleware.TimeZoneMiddleware",
    "api.middleware.RequestLogMiddleware",
]

# Everything goes to stdout, which Render keeps, also with DEBUG=False: request errors with their
# tracebacks (django.request), one line per API request (mikhuy.requests) and our own apps.
# The loggers propagate to the root handler; root itself stays at WARNING for libraries.
LOGGING = {
    "version": 1,
    "disable_existing_loggers": False,
    "formatters": {"plain": {"format": "%(asctime)s %(levelname)s %(name)s: %(message)s"}},
    "handlers": {
        "console": {
            "class": "logging.StreamHandler",
            "stream": "ext://sys.stdout",
            "formatter": "plain",
        }
    },
    "root": {"handlers": ["console"], "level": "WARNING"},
    "loggers": {
        "django.request": {"level": "ERROR"},
        **{name: {"level": "INFO"} for name in ["mikhuy", "accounts", "api", "content", "game"]},
    },
}

ROOT_URLCONF = "mikhuy.urls"
WSGI_APPLICATION = "mikhuy.wsgi.application"

TEMPLATES = [
    {
        "BACKEND": "django.template.backends.django.DjangoTemplates",
        "APP_DIRS": True,
        "OPTIONS": {
            "context_processors": [
                "django.template.context_processors.request",
                "django.contrib.auth.context_processors.auth",
                "django.contrib.messages.context_processors.messages",
            ],
        },
    },
]

AUTH_USER_MODEL = "accounts.Player"
AUTH_PASSWORD_VALIDATORS = [
    {"NAME": f"django.contrib.auth.password_validation.{name}"}
    for name in (
        "UserAttributeSimilarityValidator",
        "MinimumLengthValidator",
        "CommonPasswordValidator",
        "NumericPasswordValidator",
    )
]
DEFAULT_AUTO_FIELD = "django.db.models.BigAutoField"

LANGUAGE_CODE = "en-us"
TIME_ZONE = "UTC"
USE_TZ = True

STATIC_URL = "/static/"
STATIC_ROOT = BASE_DIR / "staticfiles"
MEDIA_URL = "/media/"
MEDIA_ROOT = BASE_DIR / "media"
STORAGES = {
    "default": {"BACKEND": "django.core.files.storage.FileSystemStorage"},
    "staticfiles": {
        "BACKEND": "django.contrib.staticfiles.storage.StaticFilesStorage"
        if DEBUG
        else "whitenoise.storage.CompressedManifestStaticFilesStorage"
    },
}
mimetypes.add_type("image/webp", ".webp")  # Python 3.12 does not know it.

# Images (docs/architecture.md 2.5): "content" is public, "attempts" holds the players' photos.
# Cloudflare R2 when it is configured, folders on the local disk otherwise.
R2_ENABLED = bool(os.environ.get("R2_ACCESS_KEY_ID"))
if R2_ENABLED:
    _r2 = {
        "access_key": os.environ["R2_ACCESS_KEY_ID"],
        "secret_key": os.environ["R2_SECRET_ACCESS_KEY"],
        "endpoint_url": os.environ["R2_ENDPOINT_URL"],
        "region_name": "auto",
        "signature_version": "s3v4",
        "file_overwrite": False,
    }
    STORAGES["content"] = {
        "BACKEND": "storages.backends.s3.S3Storage",
        "OPTIONS": {
            **_r2,
            "bucket_name": os.environ["R2_CONTENT_BUCKET"],
            "custom_domain": os.environ["R2_CONTENT_PUBLIC_URL"]
            .removeprefix("https://")
            .rstrip("/"),
            "querystring_auth": False,
            "object_parameters": {"CacheControl": "public, max-age=31536000, immutable"},
        },
    }
    STORAGES["attempts"] = {
        "BACKEND": "storages.backends.s3.S3Storage",
        "OPTIONS": {
            **_r2,
            "bucket_name": os.environ["R2_ATTEMPTS_BUCKET"],
            "querystring_auth": True,
            "querystring_expire": 3600,
        },
    }
else:
    for _alias in ("content", "attempts"):
        STORAGES[_alias] = {
            "BACKEND": "django.core.files.storage.FileSystemStorage",
            "OPTIONS": {"location": MEDIA_ROOT / _alias, "base_url": f"{MEDIA_URL}{_alias}/"},
        }

REST_FRAMEWORK = {
    # "Bearer <access token>" (the app). Development tokens, as "Token <token>" or
    # "Bearer <token>", only with ALLOW_DEV_TOKENS.
    "DEFAULT_AUTHENTICATION_CLASSES": [
        "api.authentication.BearerAuthentication",
        "api.authentication.DevTokenAuthentication",
    ],
    "DEFAULT_THROTTLE_RATES": {"auth": "20/min"},
    # Proxies in front of the app, to find the caller's address in X-Forwarded-For. Unset: the
    # whole header is the address, which a caller can vary to get around the rate limit.
    "NUM_PROXIES": env.int("NUM_PROXIES", default=None),
    "DEFAULT_PERMISSION_CLASSES": ["rest_framework.permissions.IsAuthenticated"],
    "DEFAULT_RENDERER_CLASSES": ["rest_framework.renderers.JSONRenderer"],
    "DEFAULT_SCHEMA_CLASS": "drf_spectacular.openapi.AutoSchema",
    "TEST_REQUEST_DEFAULT_FORMAT": "json",
}

SIMPLE_JWT = {
    "ACCESS_TOKEN_LIFETIME": timedelta(minutes=60),
    "REFRESH_TOKEN_LIFETIME": timedelta(days=30),
    "ROTATE_REFRESH_TOKENS": True,
    "BLACKLIST_AFTER_ROTATION": True,
    "SIGNING_KEY": JWT_SIGNING_KEY,
}

SPECTACULAR_SETTINGS = {
    "TITLE": "Mikhuy API",
    "DESCRIPTION": "Player data for the Mikhuy app. The contract lives in `docs/api`.",
    "VERSION": "1.0.0",
    "SERVE_INCLUDE_SCHEMA": False,
    "SERVE_PERMISSIONS": ["api.permissions.CanReadDocs"],
    "SERVE_AUTHENTICATION": ["rest_framework.authentication.SessionAuthentication"],
    "SWAGGER_UI_DIST": "SIDECAR",
    "SWAGGER_UI_FAVICON_HREF": "SIDECAR",
    "REDOC_DIST": "SIDECAR",
    "COMPONENT_SPLIT_REQUEST": True,  # Uploads are shown as files, not as URLs.
    # Passport and recipe payloads share one dish status.
    "ENUM_NAME_OVERRIDES": {"DishStatusEnum": "api.serializers.DISH_STATUSES"},
}

if not DEBUG:
    SECURE_PROXY_SSL_HEADER = ("HTTP_X_FORWARDED_PROTO", "https")
    SECURE_SSL_REDIRECT = True
    SECURE_REDIRECT_EXEMPT = [r"^healthz$"]  # Hosts probe the container over plain HTTP.
    SESSION_COOKIE_SECURE = True
    CSRF_COOKIE_SECURE = True
    SECURE_HSTS_SECONDS = 365 * 24 * 60 * 60
    # HSTS for subdomains and browser preload lists affect the whole domain and are hard to
    # undo, so they wait until the domain is decided.
    SILENCED_SYSTEM_CHECKS = ["security.W005", "security.W021"]

if SENTRY_DSN := env("SENTRY_DSN", default=""):
    # Request bodies of /auth/* hold tokens. Local variables can hold photos and the AI key.
    sentry_sdk.init(
        dsn=SENTRY_DSN,
        send_default_pii=False,
        max_request_body_size="never",
        include_local_variables=False,
    )
