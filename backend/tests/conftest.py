from io import BytesIO

import pytest
from django.core.cache import cache
from django.core.files.uploadedfile import SimpleUploadedFile
from django.core.management import call_command
from django.utils import timezone
from PIL import Image
from rest_framework.test import APIClient
from rest_framework_simplejwt.tokens import AccessToken

from accounts import provider_tokens
from tests import provider_keys as keys
from tests.factories import PlayerFactory


@pytest.fixture(autouse=True)
def media_root(settings, tmp_path):
    settings.MEDIA_ROOT = tmp_path
    return tmp_path


@pytest.fixture(autouse=True)
def env_settings(settings):
    """The same for everyone, whatever the local .env says."""
    settings.ALLOW_DEV_TOKENS = False
    settings.ALLOW_SIMULATED_SCORE = False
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
    def build(image_format="JPEG", name="dish.jpg"):
        buffer = BytesIO()
        Image.new("RGB", (8, 8), "red").save(buffer, image_format)
        return SimpleUploadedFile(name, buffer.getvalue())

    return build
