"""`simulatedScore` in POST /attempts: testers choose the score until the AI scoring exists."""

import pytest
from django.urls import reverse

from accounts.models import Player
from game import services
from game.models import Attempt, DishProgress, ScoringUsage, Streak
from game.services import request_review
from tests.contract.golden import assert_matches_contract
from tests.factories import AttemptFactory, DishFactory, country_with_dishes


@pytest.fixture
def allowed(settings):
    settings.ALLOW_SIMULATED_SCORE = True


@pytest.fixture
def staff(db):
    return Player.objects.create_superuser("staff", password="staff-password")


def post(api, dish, **fields):
    return api.post("/api/v1/attempts", {"dishId": dish.pk, **fields}, format="multipart")


def assert_nothing_saved():
    for model in [Attempt, DishProgress, Streak, ScoringUsage]:
        assert not model.objects.exists()


@pytest.mark.parametrize(
    ("score", "counts", "status"),
    [(0, False, "tried"), (49, False, "tried"), (50, True, "cooked"), (100, True, "cooked")],
)
def test_the_chosen_score_is_used_without_a_photo(allowed, api, player, score, counts, status):
    dish = country_with_dishes().dishes.first()
    response = post(api, dish, simulatedScore=score)

    assert response.status_code == 200, response.content
    body = response.json()
    assert (body["score"], body["counts"], body["photoUrl"]) == (score, counts, None)
    assert body["breakdown"] == dict.fromkeys(["resemblance", "presentation", "doneness"], score)
    assert body["compliment"] and body["tip"]
    assert body["streakWeeks"] == 1

    attempt = Attempt.objects.get()
    assert (attempt.ai_model, attempt.ai_score, attempt.photo.name) == ("simulated", score, "")
    assert not ScoringUsage.objects.exists()

    passport = api.get(f"/api/v1/passport/countries/{dish.country_id}").json()
    cooked = next(item for item in passport["dishes"] if item["dishId"] == dish.pk)
    assert (cooked["status"], cooked["bestScore"], cooked["photoUrl"]) == (status, score, None)


@pytest.mark.parametrize("value", ["-1", "101", "49.5", "abc", "", " ", "true", "null"])
def test_invalid_scores_are_refused(allowed, api, make_photo, value):
    dish = DishFactory()
    for fields in [{}, {"photo": make_photo()}]:
        response = post(api, dish, simulatedScore=value, **fields)
        assert response.status_code == 400
        assert response.json().keys() == {"simulatedScore"}
    assert_nothing_saved()


@pytest.mark.parametrize("value", ["80", "abc", ""])
def test_refused_when_the_setting_is_off(api, make_photo, value):
    response = post(api, DishFactory(), simulatedScore=value, photo=make_photo())

    assert response.status_code == 400
    assert response.json() == {"version": 1, "error": "simulated_score_disabled"}
    assert_nothing_saved()


@pytest.mark.parametrize("setting", [True, False])
def test_a_normal_request_is_unchanged(api, player, make_photo, settings, setting):
    settings.ALLOW_SIMULATED_SCORE = setting
    dish = DishFactory()

    response = post(api, dish)
    assert response.status_code == 400
    assert response.json() == {"photo": ["No file was submitted."]}
    assert_nothing_saved()

    assert post(api, dish, photo=make_photo()).status_code == 200
    assert Attempt.objects.get().ai_model == "fake"
    assert ScoringUsage.objects.get(player=player).count == 1


def test_a_photo_is_still_checked_and_stored(allowed, api, make_photo):
    dish = DishFactory()
    assert post(api, dish, simulatedScore=80, photo=make_photo("GIF")).status_code == 400
    assert_nothing_saved()

    assert post(api, dish, simulatedScore=80, photo=make_photo()).json()["score"] == 80
    assert len(Attempt.objects.get().photo.read()) > 0


def test_a_lower_score_does_not_replace_the_best(allowed, api, player):
    dish = DishFactory()
    best = post(api, dish, simulatedScore=80).json()
    assert post(api, dish, simulatedScore=60).json()["score"] == 60

    progress = DishProgress.objects.get(player=player, dish=dish)
    assert progress.best_score == 80
    assert progress.best_attempt.public_id == best["attemptId"]


def test_the_fifth_dish_conquers_the_country(allowed, api, player):
    country = country_with_dishes(cooked_by=player, cooked=4)
    fifth = country.dishes.get(order=5)

    def state():
        return api.get(f"/api/v1/countries/{country.pk}/dishes").json()["state"]

    post(api, fifth, simulatedScore=49)
    assert state() == "in_progress"
    post(api, fifth, simulatedScore=50)
    assert state() == "conquered"


def test_response_matches_the_contract(allowed, api, player):
    request_review(AttemptFactory(player=player, ai_score=44))  # The example has a pending one.
    response = post(api, DishFactory(), simulatedScore=42)
    assert_matches_contract(response, "attempt-result.json", exact=False)


def test_an_error_while_saving_is_not_hidden_without_a_photo(player, monkeypatch):
    def fail(*args):
        raise RuntimeError

    monkeypatch.setattr(services, "refresh_dish_progress", fail)
    with pytest.raises(RuntimeError):
        services.submit_attempt(player, DishFactory(), simulated_score=80)
    assert_nothing_saved()


def test_review_admin_works_without_a_photo(allowed, api, client, staff):
    attempt_id = post(api, DishFactory(), simulatedScore=40).json()["attemptId"]
    assert api.post(f"/api/v1/attempts/{attempt_id}/review").status_code == 201
    review = Attempt.objects.get().review
    client.force_login(staff)

    queue = reverse("admin:game_manualreview_changelist")
    image = reverse("admin:game_manualreview_image", args=[review.pk, "photo"])
    page = client.get(queue).content.decode()
    assert review.public_id in page and image not in page
    detail = reverse("admin:game_manualreview_change", args=[review.pk])
    assert client.get(detail).status_code == 200
    assert client.get(image).status_code == 404
    action = {"action": "approve_with_score", "_selected_action": [review.pk]}
    assert "Your score" in client.post(queue, action).content.decode()
    client.post(queue, {**action, "apply": "1", f"{review.public_id}-score": "70"})
    assert DishProgress.objects.get().best_score == 70


def test_admin_finds_and_deletes_simulated_attempts(allowed, api, player, client, staff):
    cooked, only_simulated = DishFactory(), DishFactory()
    real = AttemptFactory(player=player, dish=cooked, ai_score=60)
    post(api, cooked, simulatedScore=100)
    post(api, only_simulated, simulatedScore=100)
    simulated = list(Attempt.objects.filter(ai_model="simulated"))
    client.force_login(staff)
    url = reverse("admin:game_attempt_changelist")

    assert "?ai_model=simulated" in client.get(url).content.decode()
    page = client.get(url, {"ai_model": "simulated"}).content.decode()
    assert all(attempt.public_id in page for attempt in simulated)
    assert real.public_id not in page
    detail = reverse("admin:game_attempt_change", args=[simulated[0].pk])
    assert client.get(detail).status_code == 200

    selected = {"_selected_action": [attempt.pk for attempt in simulated]}
    client.post(url, {"action": "delete_selected", "post": "yes", **selected})

    assert Attempt.objects.get() == real
    progress = DishProgress.objects.get()  # The real attempt is the best one again.
    assert (progress.best_attempt, progress.best_score) == (real, 60)


def test_admin_deletes_one_attempt(player, client, staff):
    dish = DishFactory()
    real = AttemptFactory(player=player, dish=dish, ai_score=60)
    best = AttemptFactory(player=player, dish=dish, ai_score=100, ai_model="simulated")
    client.force_login(staff)

    client.post(reverse("admin:game_attempt_delete", args=[best.pk]), {"post": "yes"})

    assert DishProgress.objects.get().best_attempt == real
