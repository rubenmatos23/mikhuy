from io import BytesIO

import pytest
from django.core.files.uploadedfile import SimpleUploadedFile
from django.utils import timezone
from PIL import Image
from rest_framework.authtoken.models import Token
from rest_framework.test import APIClient

from tests.factories import PlayerFactory


@pytest.fixture(autouse=True)
def media_root(settings, tmp_path):
    settings.MEDIA_ROOT = tmp_path
    return tmp_path


@pytest.fixture
def player(db):
    return PlayerFactory()


@pytest.fixture
def client_for():
    """An API client that signs in like the app: with a real token."""

    def build(player):
        token, _ = Token.objects.get_or_create(user=player)
        client = APIClient()
        client.credentials(HTTP_AUTHORIZATION=f"Token {token.key}")
        return client

    return build


@pytest.fixture
def api(player, client_for):
    return client_for(player)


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
