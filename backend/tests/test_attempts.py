import pytest
from django.core.files.uploadedfile import SimpleUploadedFile

from game import services
from game.models import Attempt, DishProgress, ScoringUsage
from game.scoring import FakeScorer
from tests.factories import DishFactory


def post(api, dish_id, photo):
    return api.post("/api/v1/attempts", {"dishId": dish_id, "photo": photo}, format="multipart")


def files_in(folder):
    return {path.name for path in folder.rglob("*") if path.is_file()}


def test_attempt_updates_progress_and_usage_and_stores_the_photo(
    api, player, make_photo, media_root, settings
):
    settings.SCORING_DAILY_LIMIT_FREE = 2
    dish = DishFactory()
    first = post(api, dish.pk, make_photo())
    second = post(api, dish.pk, make_photo("PNG", "dish.jpg"))

    assert first.status_code == second.status_code == 200
    best = max(first.json()["score"], second.json()["score"])
    assert DishProgress.objects.get(player=player, dish=dish).best_score == best
    assert ScoringUsage.objects.get(player=player).count == 2
    assert files_in(media_root / "attempts" / "attempts" / player.public_id) == {
        f"{first.json()['attemptId']}.jpg",
        f"{second.json()['attemptId']}.png",
    }
    assert len(Attempt.objects.first().photo.read()) > 0


def test_nothing_is_kept_when_saving_fails(player, make_photo, media_root, monkeypatch):
    dish = DishFactory()

    def fail(*args):
        assert files_in(media_root)
        raise RuntimeError

    monkeypatch.setattr(services, "refresh_dish_progress", fail)
    with pytest.raises(RuntimeError):
        services.submit_attempt(player, dish, make_photo())

    assert not Attempt.objects.exists()
    assert not files_in(media_root)


def test_bad_uploads_are_rejected(api, make_photo, settings):
    dish, hidden = DishFactory(), DishFactory(published=False)
    text = SimpleUploadedFile("dish.jpg", b"<script>")

    assert post(api, "nope", make_photo()).json().keys() == {"dishId"}
    assert post(api, hidden.pk, make_photo()).json().keys() == {"dishId"}
    assert post(api, dish.pk, text).json().keys() == {"photo"}
    assert post(api, dish.pk, make_photo("GIF", "dish.gif")).json().keys() == {"photo"}
    settings.MAX_PHOTO_BYTES = 10
    assert post(api, dish.pk, make_photo()).status_code == 400
    assert not Attempt.objects.exists()


def test_deleting_a_player_deletes_their_photos(
    api, player, make_photo, media_root, django_capture_on_commit_callbacks
):
    post(api, DishFactory().pk, make_photo())
    assert files_in(media_root)
    with django_capture_on_commit_callbacks(execute=True):
        player.delete()
    assert not files_in(media_root)


def test_fake_scorer_is_deterministic(db):
    dish = DishFactory()
    for seed in range(200):
        score = FakeScorer().score(bytes([seed]), dish, [])
        assert score == FakeScorer().score(bytes([seed]), dish, [])
        parts = [score.score, score.resemblance, score.presentation, score.doneness]
        assert all(0 <= part <= 100 for part in parts)
