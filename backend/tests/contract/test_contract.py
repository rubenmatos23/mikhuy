from datetime import UTC, date, datetime

import pytest
from rest_framework.authtoken.models import Token
from rest_framework.test import APIClient

from accounts.models import Player, PublicIdCounter, SocialIdentity
from game import services
from game.models import ManualReview, Streak
from game.scoring import FakeScorer, ScoreResult
from tests.contract.golden import assert_matches_contract, assert_same_shape, golden
from tests.factories import (
    AttemptFactory,
    ContinentFactory,
    CountryFactory,
    DishFactory,
    PlayerFactory,
    country_with_dishes,
)
from tests.provider_keys import google_token

# Scores of the 13 dishes cooked outside Italy. With Italy's 82 and 76: average 80, best 91.
OTHER_SCORES = {
    "PER": [91, 84, 72, 88, 79],
    "MEX": [78, 85, 64],
    "CZE": [81, 74, 90, 69],
    "JPN": [87],
    "FRA": [],
}
# The order of the app's recipes, which is not the order of the payload.
ITALY = [
    "ita-carbonara",
    "ita-pizza-margherita",
    "ita-risotto-milanese",
    "ita-lasagne",
    "ita-tiramisu",
]


def set_next_number(prefix, number):
    PublicIdCounter.objects.update_or_create(prefix=prefix, defaults={"last_value": number - 1})


@pytest.fixture
def player(db, set_now):
    """The player of the golden files, in a world of 30 countries."""
    set_now(datetime(2026, 12, 5, 18, tzinfo=UTC))
    set_next_number("u", 1)
    profile = golden("settings.json")["profile"]
    player = PlayerFactory(
        display_name=profile["displayName"],
        email=profile["email"],
        date_joined=datetime(2026, 11, 9, 12, tzinfo=UTC),
        xp=95,
        level=2,
    )
    SocialIdentity.objects.create(player=player, provider="google", subject="1")
    Streak.objects.create(player=player, weeks=3, last_week=date(2026, 11, 29))

    for order, item in enumerate(golden("passport.json")["continents"]):
        continent = ContinentFactory(id=item["id"], name=item["name"], order=order)
        for example in item["countries"]:
            country = CountryFactory(
                code=example["code"], name=example["name"], continent=continent
            )
            if country.code == "ITA":
                cook_italy(player, country)
            else:
                cook(player, country)
        # The countries that the short example leaves out.
        for _ in range(item["total"] - len(item["countries"])):
            country_with_dishes(continent=continent, name="Zz")
    return player


def cook(player, country):
    scores = OTHER_SCORES[country.code]
    for index in range(5):
        dish = DishFactory(country=country, order=index)
        if index < len(scores):
            AttemptFactory(player=player, dish=dish, ai_score=scores[index])


def cook_italy(player, country):
    for item in golden("passport-country-ITA.json")["dishes"]:
        dish = DishFactory(
            id=item["dishId"],
            name=item["name"],
            country=country,
            order=ITALY.index(item["dishId"]),
        )
        if item["bestScore"] is not None:
            AttemptFactory(
                player=player,
                dish=dish,
                ai_score=item["bestScore"],
                local_date=date.fromisoformat(item["cookedAt"]),
            )


def test_home(api):
    response = api.get("/api/v1/home")

    assert_matches_contract(response, "home.json", exact=False)
    actual, expected = response.json(), golden("home.json")
    assert actual["player"] == expected["player"]
    assert actual["progress"] == expected["progress"]
    assert len(actual["countries"]) == actual["progress"]["total"]
    by_code = {country["code"]: country for country in actual["countries"]}
    for country in expected["countries"]:
        assert by_code[country["code"]] == country


def test_settings(api):
    assert_matches_contract(api.get("/api/v1/settings"), "settings.json")


def test_passport(api):
    response = api.get("/api/v1/passport")

    assert response.status_code == 200
    actual, expected = response.json(), golden("passport.json")
    country_example = expected["continents"][0]["countries"][0]
    for continent, example in zip(actual["continents"], expected["continents"], strict=True):
        assert len(continent["countries"]) == continent["total"]
        for country in continent["countries"]:
            assert_same_shape(country, country_example)
        # Countries missing from the example sort last, so it is the start of the real list.
        continent["countries"] = continent["countries"][: len(example["countries"])]
    assert_same_shape(actual, expected)
    assert actual == expected


def test_passport_country(api):
    response = api.get("/api/v1/passport/countries/ITA")
    assert_matches_contract(response, "passport-country-ITA.json")


def test_attempt_result(api, player, make_photo, monkeypatch):
    example = golden("attempt-result.json")
    pending = example["manualReview"]["pending"]
    ceviche = DishFactory(id=pending["dishId"], name=pending["dishName"])
    pozole = DishFactory(id=example["dishId"])
    set_next_number("att", 31)
    attempt = AttemptFactory(player=player, dish=ceviche, ai_score=44)
    set_next_number("rev", 7)
    ManualReview.objects.create(
        attempt=attempt, player=player, requested_at=datetime(2026, 12, 3, 20, tzinfo=UTC)
    )
    set_next_number("att", 42)
    result = ScoreResult(
        score=example["score"],
        **example["breakdown"],
        compliment=example["compliment"],
        tip=example["tip"],
        model="fake",
    )
    monkeypatch.setattr(services, "get_scorer", lambda: FakeScorer(result))

    response = api.post(
        "/api/v1/attempts", {"dishId": pozole.pk, "photo": make_photo()}, format="multipart"
    )

    assert_matches_contract(response, "attempt-result.json")


def test_new_player_gets_the_same_keys(db, client_for):
    """Nothing cooked, no sign-in provider: values may be null, keys may not be missing."""
    api = client_for(Player.objects.create(username="new"))
    payload, example = api.get("/api/v1/settings").json(), golden("settings.json")

    assert payload.keys() == example.keys()
    for section in ["profile", "stats", "passport", "preferences", "account"]:
        assert payload[section].keys() == example[section].keys()
    assert payload["stats"]["averageScore"] is None
    assert payload["stats"]["bestScore"] is None
    assert payload["profile"]["signInProvider"] is None


def test_new_player_settings_sections_match_the_contract(db, client_for):
    """No Preferences or Streak rows: defaults of the contract's types, nulls where allowed."""
    api = client_for(Player.objects.create(username="fresh"))
    payload, example = api.get("/api/v1/settings").json(), golden("settings.json")
    for section in ["passport", "preferences", "account"]:
        assert_same_shape(payload[section], example[section], f"$.{section}")
    assert payload["preferences"]["diet"] == []
    assert payload["profile"]["avatarUrl"] is None
    assert payload["profile"]["homeCountry"] is None
    assert payload["stats"]["streakWeeks"] == 0


def test_settings_with_a_dev_token_as_bearer(player, settings):
    """Debug apps send a `seed_demo` token this way; staging once refused it with a 401."""
    settings.ALLOW_DEV_TOKENS = True
    client = APIClient()
    client.credentials(HTTP_AUTHORIZATION=f"Bearer {Token.objects.create(user=player).key}")
    assert_matches_contract(client.get("/api/v1/settings"), "settings.json")


def test_auth_session(client, player, provider_keys, monkeypatch):
    """Everything equal to the golden file except the two tokens."""
    now = datetime(2026, 12, 21, 18, 30, tzinfo=UTC)
    monkeypatch.setattr("rest_framework_simplejwt.tokens.aware_utcnow", lambda: now)
    body = {"idToken": google_token(sub="1")}
    response = client.post("/api/v1/auth/google", body, content_type="application/json")
    assert_matches_contract(response, "auth-session.json", exact=False)
    expected = golden("auth-session.json")
    tokens = {key: response.json()[key] for key in ["accessToken", "refreshToken"]}
    assert response.json() == {**expected, **tokens}
