import logging

import pytest
from rest_framework.authtoken.models import Token

from accounts.models import Player


@pytest.mark.parametrize(
    ("method", "path"),
    [
        ("get", "home"),
        ("get", "settings"),
        ("get", "passport"),
        ("get", "passport/countries/ITA"),
        ("post", "attempts"),
        ("post", "attempts/att_0001/review"),
    ],
)
def test_endpoints_need_a_token(db, client, method, path):
    assert getattr(client, method)(f"/api/v1/{path}").status_code == 401


def test_time_zone_header_is_stored_when_valid(api, player):
    api.get("/api/v1/home", headers={"X-Time-Zone": "America/Lima"})
    for ignored in ["Mars/Base", "../etc/passwd", ""]:
        assert api.get("/api/v1/home", headers={"X-Time-Zone": ignored}).status_code == 200
    player.refresh_from_db()
    assert player.time_zone == "America/Lima"


def test_healthz(db, client):
    assert client.get("/healthz").content == b"ok"


@pytest.mark.parametrize("path", ["/api/schema/", "/api/docs/", "/api/redoc/"])
def test_docs_are_for_staff_unless_public(db, client, settings, path):
    settings.DOCS_PUBLIC = False
    assert client.get(path).status_code == 403
    client.force_login(Player.objects.create_user("staff", is_staff=True))
    assert client.get(path).status_code == 200
    client.logout()
    settings.DOCS_PUBLIC = True
    page = client.get(path)
    assert page.status_code == 200
    assert b"cdn." not in page.content


@pytest.mark.parametrize("keyword", ["Bearer", "Token"])
def test_token_is_accepted_as_bearer_or_token(player, client, keyword):
    token, _ = Token.objects.get_or_create(user=player)
    response = client.get("/api/v1/home", headers={"Authorization": f"{keyword} {token.key}"})
    assert response.status_code == 200


def test_wrong_bearer_token_is_refused_with_a_bearer_challenge(db, client):
    response = client.get("/api/v1/home", headers={"Authorization": "Bearer not-a-token"})
    assert response.status_code == 401
    assert response.headers["WWW-Authenticate"].startswith("Bearer")


def test_api_requests_are_logged_without_the_token(api, player, caplog):
    caplog.set_level(logging.INFO, logger="mikhuy.requests")
    api.get("/api/v1/home")
    (line,) = [r.getMessage() for r in caplog.records if r.name == "mikhuy.requests"]
    assert line.startswith("GET /api/v1/home 200 ")
    assert line.endswith(f"player={player.public_id}")
    token = api._credentials["HTTP_AUTHORIZATION"].split()[1]
    assert token not in caplog.text


def test_refused_requests_are_logged_without_a_player(db, client, caplog):
    caplog.set_level(logging.INFO, logger="mikhuy.requests")
    client.get("/api/v1/home")
    (line,) = [r.getMessage() for r in caplog.records if r.name == "mikhuy.requests"]
    assert line.startswith("GET /api/v1/home 401 ")
    assert line.endswith("player=-")
