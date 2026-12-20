import time
from datetime import timedelta

import jwt
import pytest
from google.auth.exceptions import TransportError
from rest_framework.authtoken.models import Token
from rest_framework_simplejwt.tokens import AccessToken, RefreshToken

from accounts import provider_tokens, sessions
from accounts.models import Player, Preferences, SocialIdentity
from game.models import Streak
from tests.contract.golden import assert_same_shape, golden
from tests.factories import PlayerFactory
from tests.provider_keys import OTHER_KEY, RAW_NONCE, apple_token, google_token

pytestmark = [pytest.mark.django_db, pytest.mark.usefixtures("provider_keys")]

TOKEN_INVALID = {"version": 1, "error": "provider_token_invalid"}
SESSION_EXPIRED = {"version": 1, "error": "session_expired"}
HOUR_AGO = int(time.time()) - 3600


@pytest.fixture
def post(client):
    return lambda path, body: client.post(
        f"/api/v1/auth/{path}", body, content_type="application/json"
    )


@pytest.fixture
def google(post):
    return lambda token=None: post("google", {"idToken": token or google_token()})


@pytest.fixture
def apple(post):
    def sign_in(token=None, nonce=RAW_NONCE, full_name=None):
        body = {"identityToken": token or apple_token(), "nonce": nonce, "fullName": full_name}
        return post("apple", body)

    return sign_in


def home(client, token, keyword="Bearer"):
    return client.get("/api/v1/home", headers={"Authorization": f"{keyword} {token}"}).status_code


# Google


def test_google_creates_a_player_the_first_time(google, client):
    response = google()
    assert response.status_code == 200
    session = response.json()
    assert session["isNewPlayer"] is True
    player = Player.objects.get()
    assert session["player"] == {
        "id": player.public_id,
        "displayName": "Ana Quispe",
        "avatarUrl": "https://example.com/ana.jpg",
        "signInProvider": "google",
    }
    assert player.email == "ana@example.com"
    assert not player.has_usable_password()
    assert not player.is_staff
    identity = SocialIdentity.objects.get(player=player)
    assert (identity.provider, identity.subject, identity.email) == (
        "google",
        "google-1",
        "ana@example.com",
    )
    assert Preferences.objects.filter(player=player).exists()
    assert Streak.objects.filter(player=player).exists()
    assert home(client, session["accessToken"]) == 200


def test_google_finds_the_player_again_and_keeps_their_name(google):
    first = google().json()
    Player.objects.update(display_name="Chef Ana")
    second = google(google_token(name="Other", aud="google-ios")).json()
    assert second["isNewPlayer"] is False
    assert second["player"] == {**first["player"], "displayName": "Chef Ana"}
    assert Player.objects.count() == 1


def test_the_same_email_never_joins_two_accounts(google, apple):
    PlayerFactory(email="ana@example.com", is_staff=True)
    google()
    apple(apple_token(email="ana@example.com"))
    assert Player.objects.filter(email="ana@example.com").count() == 3


@pytest.mark.parametrize(
    "claims",
    [
        {"aud": "another-app"},
        {"exp": HOUR_AGO, "iat": HOUR_AGO - 600},
        {"iss": "https://evil.example"},
        {"key": OTHER_KEY},
    ],
    ids=["audience", "expired", "issuer", "signature"],
)
def test_bad_provider_tokens_are_refused(google, apple, claims):
    for response in [google(google_token(**claims)), apple(apple_token(**claims))]:
        assert response.status_code == 401
        assert response.json() == TOKEN_INVALID
    assert not Player.objects.exists()


def test_garbage_is_refused_and_not_logged(google, apple, caplog):
    for response in [google("secret.garbage"), apple("secret.garbage"), google("secret")]:
        assert response.status_code == 401
    assert "secret" not in caplog.text


def test_a_token_of_one_provider_is_no_token_of_the_other(google, apple):
    assert google(apple_token()).status_code == 401
    assert apple(google_token()).status_code == 401


def test_without_client_ids_every_token_is_refused(google, apple, settings):
    settings.GOOGLE_CLIENT_IDS = settings.APPLE_CLIENT_IDS = []
    assert google().json() == apple().json() == TOKEN_INVALID


def test_provider_outage_is_not_a_bad_token(google, apple, monkeypatch):
    def fail(*args, **kwargs):
        raise TransportError("down")

    def fail_apple():
        raise jwt.PyJWKClientConnectionError("down")

    monkeypatch.setattr("google.oauth2.id_token._fetch_certs", fail)
    monkeypatch.setattr(provider_tokens.apple_keys, "fetch_data", fail_apple)
    provider_tokens.apple_keys.jwk_set_cache.jwk_set_with_timestamp = None
    for response in [google(), apple()]:
        assert response.status_code == 503
        assert response.json() == {"version": 1, "error": "provider_unavailable"}


def test_two_first_sign_ins_at_once_make_one_player(monkeypatch):
    user = provider_tokens.ProviderUser("google", "google-1", name="Ana")
    existing = sessions.sign_in(user).player
    find, calls = sessions._find_player, []

    def find_too_early(user):
        calls.append(user)
        return None if len(calls) == 1 else find(user)

    monkeypatch.setattr(sessions, "_find_player", find_too_early)
    session = sessions.sign_in(user)
    assert (session.player, session.is_new_player) == (existing, False)
    assert Player.objects.count() == 1


# Apple


def test_apple_creates_a_player_with_the_name_of_the_first_time(apple):
    session = apple(full_name={"givenName": "Ana", "familyName": "Quispe"}).json()
    assert session["isNewPlayer"] is True
    assert session["player"]["displayName"] == "Ana Quispe"
    assert session["player"]["signInProvider"] == "apple"
    again = apple().json()
    assert again["isNewPlayer"] is False
    assert again["player"] == session["player"]


def test_apple_name_fills_only_an_empty_one(apple):
    assert apple().json()["player"]["displayName"] == ""
    late = apple(full_name={"givenName": "Ana", "familyName": None}).json()
    assert late["player"]["displayName"] == "Ana"
    other = apple(full_name={"givenName": "Eva", "familyName": ""}).json()
    assert other["player"]["displayName"] == "Ana"


def test_apple_needs_the_raw_nonce(apple):
    claim = jwt.decode(apple_token(), options={"verify_signature": False})["nonce"]
    for nonce in ["another", claim]:
        assert apple(nonce=nonce).json() == TOKEN_INVALID


# Our tokens


def test_refresh_gives_a_new_session_and_works_once(google, post, client):
    old = google().json()
    response = post("refresh", {"refreshToken": old["refreshToken"]})
    assert response.status_code == 200
    new = response.json()
    assert_same_shape(new, {**golden("auth-session.json"), "player": old["player"]})
    assert new["refreshToken"] != old["refreshToken"]
    assert new["isNewPlayer"] is False
    assert home(client, new["accessToken"]) == 200

    reused = post("refresh", {"refreshToken": old["refreshToken"]})
    assert (reused.status_code, reused.json()) == (401, SESSION_EXPIRED)
    assert post("refresh", {"refreshToken": new["refreshToken"]}).status_code == 200


def test_refresh_refuses_tokens_that_do_not_work(player, post):
    expired = RefreshToken.for_user(player)
    expired.set_exp(lifetime=-timedelta(seconds=1))
    for token in [expired, AccessToken.for_user(player), "garbage"]:
        response = post("refresh", {"refreshToken": str(token)})
        assert (response.status_code, response.json()) == (401, SESSION_EXPIRED)


def test_logout_revokes_the_refresh_token(google, post):
    token = google().json()["refreshToken"]
    for _ in range(2):
        response = post("logout", {"refreshToken": token})
        assert (response.status_code, response.content) == (204, b"")
    assert post("refresh", {"refreshToken": token}).json() == SESSION_EXPIRED


def test_deactivated_players_are_locked_out(google, post, client):
    session = google().json()
    Player.objects.update(is_active=False)
    assert google().json() == TOKEN_INVALID
    assert post("refresh", {"refreshToken": session["refreshToken"]}).json() == SESSION_EXPIRED
    assert home(client, session["accessToken"]) == 401


def test_a_refresh_token_or_an_expired_one_opens_no_endpoint(player, client):
    expired = AccessToken.for_user(player)
    expired.set_exp(lifetime=-timedelta(seconds=1))
    assert home(client, AccessToken.for_user(player)) == 200
    assert home(client, RefreshToken.for_user(player)) == 401
    assert home(client, expired) == 401


def test_tokens_are_signed_with_their_own_key(player, client, settings):
    claims = AccessToken.for_user(player).payload
    assert home(client, jwt.encode(claims, settings.JWT_SIGNING_KEY, "HS256")) == 200
    assert home(client, jwt.encode(claims, settings.SECRET_KEY.ljust(32, "0"), "HS256")) == 401
    assert home(client, jwt.encode(claims, None, "none")) == 401


# Development tokens


@pytest.mark.parametrize("keyword", ["Bearer", "Token"])
def test_dev_tokens_work_only_when_enabled(player, client, settings, keyword):
    token = Token.objects.create(user=player).key
    assert home(client, token, keyword) == 401
    settings.ALLOW_DEV_TOKENS = True
    assert home(client, token, keyword) == 200
    assert home(client, "0" * 40, keyword) == 401


def test_a_refused_jwt_is_never_tried_as_a_dev_token(player, client, settings):
    settings.ALLOW_DEV_TOKENS = True
    refresh = str(RefreshToken.for_user(player))
    Token.objects.create(user=player, key=refresh[:36] + ".a.b")
    assert home(client, refresh[:36] + ".a.b") == 401
    assert home(client, AccessToken.for_user(player)) == 200


# The endpoints


@pytest.mark.parametrize("path", ["google", "apple", "refresh", "logout"])
def test_a_missing_token_is_a_bad_request(post, path):
    assert post(path, {}).status_code == 400


def test_an_expired_access_token_in_the_header_does_not_block_a_refresh(player, client):
    response = client.post(
        "/api/v1/auth/refresh",
        {"refreshToken": str(RefreshToken.for_user(player))},
        content_type="application/json",
        headers={"Authorization": "Bearer expired"},
    )
    assert response.status_code == 200


def test_auth_endpoints_are_rate_limited(post, client, player):
    codes = [post("logout", {"refreshToken": "x"}).status_code for _ in range(21)]
    assert codes == [204] * 20 + [429]
    assert post("google", {"idToken": "x"}).status_code == 429
    assert home(client, AccessToken.for_user(player)) == 200
