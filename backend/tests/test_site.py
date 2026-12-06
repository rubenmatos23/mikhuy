import pytest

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
