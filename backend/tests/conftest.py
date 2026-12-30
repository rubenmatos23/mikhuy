import random
from io import BytesIO

import pytest
from django.core.cache import cache
from django.core.files.storage import FileSystemStorage
from django.core.files.uploadedfile import SimpleUploadedFile
from django.core.management import call_command
from django.utils import timezone
from PIL import Image
from rest_framework.test import APIClient
from rest_framework_simplejwt.tokens import AccessToken

from accounts import provider_tokens
from content.models import Dish, ReferencePhoto, Step
from game.models import Attempt
from tests import provider_keys as keys
from tests.factories import PlayerFactory


@pytest.fixture(autouse=True)
def media_root(settings, tmp_path, monkeypatch):
    settings.MEDIA_ROOT = tmp_path
    local = settings.STORAGES
    settings.STORAGES = {
        **local,
        **{
            alias: {
                **local[alias],
                "OPTIONS": {**local[alias]["OPTIONS"], "location": tmp_path / alias},
            }
            for alias in ("content", "attempts")
        },
    }
    # The fields took their storage when the models were loaded.
    for field in (Dish.image, Step.image, ReferencePhoto.image, Attempt.photo):
        storage = field.field.storage
        assert isinstance(storage, FileSystemStorage)
        folder = "attempts" if field is Attempt.photo else "content"
        monkeypatch.setattr(storage, "location", str(tmp_path / folder))
    return tmp_path


@pytest.fixture(autouse=True)
def env_settings(settings):
    """The same for everyone, whatever the local .env says."""
    settings.ALLOW_DEV_TOKENS = False
    settings.ALLOW_SIMULATED_SCORE = False
    settings.SCORING_MODEL = "claude-opus-5-6"
    settings.SCORING_DAILY_LIMIT_FREE = 1
    settings.SCORING_DAILY_LIMIT_PREMIUM = 5
    settings.RETAKE_LIMIT_PER_DAY = 3
    settings.GOOGLE_CLIENT_IDS = ["google-web", "google-ios"]
    settings.APPLE_CLIENT_IDS = ["com.crazyapps.mikhuy", "com.crazyapps.mikhuy.signin"]
    cache.clear()  # The rate limit counts in the cache.


@pytest.fixture
def player(db):
    return PlayerFactory()


@pytest.fixture
def imported(db):
    call_command("import_content", verbosity=0)


@pytest.fixture
def client_for():
    """An API client that signs in like the app: with an access token."""

    def build(player):
        client = APIClient()
        client.credentials(HTTP_AUTHORIZATION=f"Bearer {AccessToken.for_user(player)}")
        return client

    return build


@pytest.fixture
def api(player, client_for):
    return client_for(player)


@pytest.fixture
def provider_keys(monkeypatch):
    """Google and Apple publish our test key. Everything else of the verification is real."""
    certificates = keys.google_certificates()
    monkeypatch.setattr("google.oauth2.id_token._fetch_certs", lambda *args: certificates)
    client = provider_tokens.jwt.PyJWKClient(provider_tokens.APPLE_KEYS_URL)
    monkeypatch.setattr(client, "fetch_data", keys.apple_key_set)
    monkeypatch.setattr(provider_tokens, "apple_keys", client)


@pytest.fixture
def set_now(monkeypatch):
    return lambda moment: monkeypatch.setattr(timezone, "now", lambda: moment)


@pytest.fixture
def make_photo():
    """Every photo looks different, unless they get the same seed."""

    def build(image_format="JPEG", name="dish.jpg", seed=None, side=128):
        cells = Image.frombytes("L", (16, 16), random.Random(seed).randbytes(256))
        buffer = BytesIO()
        cells.resize((side, side)).convert("RGB").save(buffer, image_format)
        return SimpleUploadedFile(name, buffer.getvalue())

    return build
