"""POST /attempts with `ClaudeScorer`: the real SDK, but its HTTP calls are answered here."""

import base64
import csv
import json
import os
import subprocess
import sys
from datetime import UTC, datetime
from io import BytesIO

import anthropic
import httpx2
import pytest
from django.core.files.base import ContentFile
from django.core.management import CommandError, call_command
from django.db import connection
from PIL import Image

from accounts.models import Player
from content.models import ReferencePhoto
from game import scoring, services
from game.models import Attempt, DishProgress, ScoringReservation, ScoringUsage, Streak
from game.photos import ai_jpeg, perceptual_hash
from tests.factories import AttemptFactory, DishFactory, PlayerFactory

GOOD = {
    "verdict": "ok",
    "resemblance": 80,
    "presentation": 70,
    "doneness": 90,
    "compliment": "Lovely colour.",
    "tip": "Add some herbs.",
}
MODEL = "claude-from-the-response"
NOON = datetime(2026, 12, 5, 12, tzinfo=UTC)


def reply(stop_reason="end_turn", text=None, **changes):
    text = json.dumps({**GOOD, **changes}) if text is None else text
    return httpx2.Response(
        200,
        json={
            "id": "msg_1",
            "type": "message",
            "role": "assistant",
            "model": MODEL,
            "content": [{"type": "text", "text": text}] if text else [],
            "stop_reason": stop_reason,
            "stop_sequence": None,
            "usage": {"input_tokens": 3000, "output_tokens": 200},
        },
    )


def api_error(status, **headers):
    body = {"type": "error", "error": {"type": "api_error", "message": "secret text"}}
    return httpx2.Response(status, json=body, headers=headers)


class FakeAPI:
    """Gives `answer` to each call: a response, or a function of the request."""

    def __init__(self):
        self.answer = lambda request: reply()
        self.requests = []

    def handle(self, request):
        self.requests.append(json.loads(request.content))
        return self.answer(request) if callable(self.answer) else self.answer


@pytest.fixture
def ai(settings, monkeypatch):
    settings.SCORER = "claude"
    settings.ANTHROPIC_API_KEY = "test-key"
    fake = FakeAPI()
    real_client = anthropic.DefaultHttpxClient
    monkeypatch.setattr(
        anthropic,
        "DefaultHttpxClient",
        lambda **options: real_client(transport=httpx2.MockTransport(fake.handle), **options),
    )
    monkeypatch.setattr("anthropic._base_client.INITIAL_RETRY_DELAY", 0.01)
    scoring.anthropic_client.cache_clear()
    yield fake
    scoring.anthropic_client.cache_clear()


@pytest.fixture
def dish(db):
    return DishFactory(name="Carbonara", about="Pasta with egg.")


@pytest.fixture
def send(api, dish, make_photo):
    def build(photo=None, client=api, **headers):
        body = {"dishId": dish.pk, "photo": photo or make_photo()}
        return client.post("/api/v1/attempts", body, format="multipart", headers=headers)

    return build


def assert_error(response, status, error, **fields):
    assert response.status_code == status, response.content
    assert response.json() == {"version": 1, "error": error, **fields}


def assert_no_game_state():
    for model in [Attempt, DishProgress, Streak, ScoringReservation]:
        assert not model.objects.exists()


def usage():
    row = ScoringUsage.objects.get()
    return row.count, row.scorings, row.retakes


def test_a_good_photo(ai, send, dish, caplog):
    caplog.set_level("INFO")
    response = send()

    assert response.status_code == 200, response.content
    body = response.json()
    assert (body["score"], body["counts"], body["streakWeeks"]) == (80, True, 1)
    assert body["breakdown"] == {"resemblance": 80, "presentation": 70, "doneness": 90}
    assert (body["compliment"], body["tip"]) == (GOOD["compliment"], GOOD["tip"])
    attempt = Attempt.objects.get()
    assert attempt.ai_model == MODEL
    assert len(attempt.photo_hash) == 64
    assert usage() == (1, 1, 0)
    assert not ScoringReservation.objects.exists()

    request = ai.requests[0]
    assert (request["model"], request["max_tokens"]) == ("claude-opus-5-6", 4000)
    assert request["output_config"]["effort"] == "low"
    assert request["output_config"]["format"]["type"] == "json_schema"
    assert request.keys().isdisjoint({"temperature", "top_p", "top_k", "thinking"})
    assert "input_tokens=3000 output_tokens=200" in caplog.text
    assert f"model={MODEL}" in caplog.text and "verdict=ok" in caplog.text
    image = next(part for part in request["messages"][0]["content"] if part["type"] == "image")
    assert image["source"]["data"][:40] not in caplog.text and "test-key" not in caplog.text


@pytest.mark.parametrize("reason", ["not_food", "wrong_dish", "not_a_real_dish"])
def test_retake_reasons(ai, send, reason, media_root, caplog):
    caplog.set_level("INFO")
    ai.answer = reply(
        verdict=reason, resemblance=0, presentation=0, doneness=0, compliment="", tip=""
    )

    assert_error(send(), 422, "retake_needed", reason=reason)

    assert_no_game_state()
    assert usage() == (1, 0, 1)
    assert not [path for path in media_root.rglob("*") if path.is_file()]
    assert f"Retake needed: {reason}" in caplog.text


def test_a_photo_of_any_player_cannot_be_used_again(ai, send, client_for, make_photo):
    assert send(make_photo(seed=1)).status_code == 200
    other = PlayerFactory()
    smaller_copy = make_photo("PNG", seed=1, side=100)

    assert_error(
        send(smaller_copy, client_for(other)), 422, "retake_needed", reason="duplicate_photo"
    )

    assert len(ai.requests) == 1
    assert not other.attempts.exists()
    row = ScoringUsage.objects.get(player=other)
    assert (row.count, row.scorings, row.retakes) == (0, 0, 1)


def test_hashes_of_copies_are_close_and_of_other_photos_are_not(make_photo):
    def number(**options):
        return int(perceptual_hash(make_photo(**options).read()), 16)

    first = number(seed=1)
    assert (first ^ number(seed=1, side=300)).bit_count() <= 10
    assert all((first ^ number(seed=seed)).bit_count() > 50 for seed in range(2, 30))


def timeout(request):
    raise httpx2.ReadTimeout("slow", request=request)


@pytest.mark.parametrize(
    ("answer", "calls"),
    [
        (timeout, 2),
        (lambda request: api_error(500), 2),
        (lambda request: api_error(400), 1),
        (lambda request: api_error(429, **{"retry-after": "3600"}), 1),
        (lambda request: reply("refusal", ""), 1),
        (lambda request: reply("max_tokens", '{"verdict": "ok", "resem'), 1),
        (lambda request: reply("max_tokens"), 1),
        (lambda request: reply("schema_enforcement_failed", ""), 1),
        (lambda request: reply(text="Nice dish!"), 1),
        (lambda request: reply(text=""), 1),
        (lambda request: reply(verdict="tasty"), 1),
        (lambda request: reply(doneness=101), 1),
        (lambda request: reply(doneness=-1), 1),
        (lambda request: reply(tip=" "), 1),
    ],
)
def test_no_usable_answer(ai, send, caplog, answer, calls):
    caplog.set_level("INFO")
    ai.answer = answer

    assert_error(send(), 503, "scoring_unavailable")

    assert len(ai.requests) == calls
    assert_no_game_state()
    assert usage() == (1, 0, 0)
    assert "AI scoring: model=" in caplog.text
    assert "secret text" not in caplog.text

    ai.answer = reply()
    assert send().status_code == 200  # It used up nothing.


def test_the_client_waits_25_seconds_and_retries_once(ai):
    client = scoring.anthropic_client()
    assert (client.timeout, client.max_retries) == (25, 1)


def test_daily_scoring_limit_by_plan(ai, send, player):
    assert send().status_code == 200
    assert_error(send(), 429, "scoring_limit_reached")
    assert len(ai.requests) == 1

    Player.objects.filter(pk=player.pk).update(plan=Player.Plan.PREMIUM)
    assert [send().status_code for _ in range(5)] == [200] * 4 + [429]
    assert Attempt.objects.count() == 5
    assert usage() == (5, 5, 0)


def test_three_retakes_and_no_more(ai, send, set_now):
    set_now(NOON)
    ai.answer = reply(verdict="not_food")
    for _ in range(3):
        assert send(**{"X-Time-Zone": "America/Lima"}).status_code == 422

    ai.answer = reply()
    response = send(**{"X-Time-Zone": "America/Lima"})

    assert_error(response, 429, "retake_limit_reached", resetsAt="2026-12-06T05:00:00Z")
    assert len(ai.requests) == 3
    assert_no_game_state()
    assert usage() == (3, 0, 3)


def test_a_scored_photo_after_two_retakes(ai, send):
    ai.answer = reply(verdict="wrong_dish")
    assert [send().status_code for _ in range(2)] == [422, 422]
    ai.answer = reply()
    assert send().status_code == 200
    assert usage() == (3, 1, 2)


def test_both_limits_reset_on_the_next_local_day(ai, send, settings, set_now):
    settings.RETAKE_LIMIT_PER_DAY = 1
    lima = {"X-Time-Zone": "America/Lima"}  # UTC-5
    set_now(datetime(2026, 12, 5, 23, tzinfo=UTC))
    assert send(**lima).status_code == 200

    set_now(datetime(2026, 12, 6, 4, 59, tzinfo=UTC))  # Another day in UTC, not in Lima.
    assert_error(send(**lima), 429, "scoring_limit_reached")

    set_now(datetime(2026, 12, 6, 5, tzinfo=UTC))
    ai.answer = reply(verdict="not_food")
    assert send(**lima).status_code == 422
    ai.answer = reply()
    assert_error(send(**lima), 429, "retake_limit_reached", resetsAt="2026-12-07T05:00:00Z")

    set_now(datetime(2026, 12, 7, 5, tzinfo=UTC))
    assert send(**lima).status_code == 200


@pytest.mark.parametrize(
    ("scored", "retakes", "error"),
    [(0, 0, "scoring_limit_reached"), (4, 0, "scoring_limit_reached"), (0, 2, "retake_limit")],
)
def test_two_requests_at_once_do_not_both_pass(ai, send, player, scored, retakes, error):
    """The second one arrives while the AI looks at the first photo."""
    if scored or retakes:
        Player.objects.filter(pk=player.pk).update(plan=Player.Plan.PREMIUM)
        ScoringUsage.objects.create(
            player=player, date=player.local_date(), scorings=scored, retakes=retakes
        )
    second = []

    def answer(request):
        if len(ai.requests) == 1:
            second.append(send())
        return reply()

    ai.answer = answer
    assert send().status_code == 200
    assert second[0].status_code == 429
    assert second[0].json()["error"].startswith(error)
    assert len(ai.requests) == 1


def test_a_reservation_left_by_a_crash_expires(ai, send, player, set_now):
    set_now(NOON)
    ScoringReservation.objects.create(player=player, date=NOON.date(), created_at=NOON)
    assert send().status_code == 429
    set_now(NOON + services.RESERVATION_LIFETIME * 1.1)
    assert send().status_code == 200


@pytest.mark.django_db(transaction=True)
def test_no_transaction_is_open_during_the_call(ai, send):
    def answer(request):
        assert not connection.in_atomic_block
        return reply()

    ai.answer = answer
    assert send().status_code == 200


@pytest.mark.parametrize(
    ("marks", "score", "counts"),
    [
        ((45, 38, 44), 42, False),
        ((49, 49, 50), 49, False),  # 49.33
        ((49, 50, 50), 50, True),  # 49.67
        ((50, 50, 50), 50, True),
    ],
)
def test_our_code_computes_the_score(ai, send, marks, score, counts):
    ai.answer = reply(**dict(zip(["resemblance", "presentation", "doneness"], marks, strict=True)))
    body = send().json()
    assert (body["score"], body["counts"]) == (score, counts)


def test_a_retake_leaves_earlier_progress_alone(ai, send, player, dish):
    AttemptFactory(player=player, dish=dish, ai_score=60)
    Streak.objects.create(player=player, weeks=2, last_week=NOON.date())
    ai.answer = reply(verdict="not_food")
    assert send().status_code == 422
    assert (Attempt.objects.count(), DishProgress.objects.get().best_score) == (1, 60)
    assert Streak.objects.get().weeks == 2


def test_a_photo_that_cannot_be_decoded(ai, send, make_photo):
    photo = make_photo()
    photo.file.truncate(len(photo.read()) // 2)
    photo.seek(0)
    response = send(photo)
    assert response.status_code == 400
    assert response.json().keys() == {"photo"}
    assert not ai.requests
    assert_no_game_state()


def test_images_are_turned_resized_and_stripped():
    exif = Image.Exif()
    exif[0x0112] = 6  # Turn 90 degrees clockwise.
    exif[0x010F] = "Secret camera"
    buffer = BytesIO()
    Image.new("RGB", (2000, 1000), "red").save(buffer, "JPEG", exif=exif)

    result = ai_jpeg(buffer.getvalue())

    image = Image.open(BytesIO(result))
    assert (image.format, image.size) == ("JPEG", (640, 1280))
    assert not image.getexif() and b"Secret camera" not in result


def sent(ai):
    """The labels and texts of the last message, with the images as "<image>"."""
    parts = []
    for part in ai.requests[-1]["messages"][0]["content"]:
        if part["type"] == "image":
            assert part["source"]["media_type"] == "image/jpeg"
            assert Image.open(BytesIO(base64.b64decode(part["source"]["data"]))).format == "JPEG"
        parts.append(part.get("text", "<image>"))
    return parts


def test_reference_photos_or_the_main_image_or_only_text(ai, send, dish, make_photo, settings):
    settings.SCORING_DAILY_LIMIT_FREE = 3
    send()
    label, image, text = sent(ai)
    assert label.startswith("The player's photo") and image == "<image>"
    assert "Carbonara" in text and "Pasta with egg." in text

    dish.image.save("main.jpg", ContentFile(make_photo().read()))
    send()
    assert sent(ai)[0].startswith("Reference photo 1") and sent(ai).count("<image>") == 2

    for number in range(3):
        ReferencePhoto(dish=dish).image.save(f"{number}.jpg", ContentFile(make_photo().read()))
    send()
    assert sent(ai)[2].startswith("Reference photo 2") and sent(ai).count("<image>") == 3


def test_a_missing_reference_file_does_not_stop_the_scoring(ai, send, dish):
    ReferencePhoto.objects.create(dish=dish, image="content/gone.webp")
    assert send().status_code == 200
    assert sent(ai).count("<image>") == 1


@pytest.mark.parametrize(
    ("scorer", "key", "problem"),
    [("claude", "", "ANTHROPIC_API_KEY"), ("other", "", "SCORER"), ("claude", "key", None)],
)
def test_settings_are_checked_at_startup(scorer, key, problem):
    result = subprocess.run(
        [sys.executable, "-c", "import mikhuy.settings"],
        env={**os.environ, "SCORER": scorer, "ANTHROPIC_API_KEY": key},
        capture_output=True,
        text=True,
    )
    if problem:
        assert result.returncode and "ImproperlyConfigured" in result.stderr
        assert problem in result.stderr
    else:
        assert result.returncode == 0, result.stderr


# evaluate_scorer


@pytest.fixture
def folder(tmp_path, dish, make_photo):
    folder = tmp_path / "evaluation"
    folder.mkdir()
    for name in ["a.jpg", "b.jpg"]:
        (folder / name).write_bytes(make_photo().read())
    (folder / "photos.csv").write_text(
        "file,dish_id,expected_verdict,my_score\n"
        f"a.jpg,{dish.pk},ok,75\n"
        f"b.jpg,{dish.pk},not_food,\n"
    )
    return folder


def test_evaluate_scorer(ai, folder, monkeypatch, capsys):
    monkeypatch.setattr("builtins.input", lambda prompt: "yes")
    answers = [reply(), reply(verdict="not_food"), api_error(400)]
    ai.answer = lambda request: answers[min(len(ai.requests) - 1, 2)]

    call_command("evaluate_scorer", folder, models="model-a,model-b", repeat=2)

    assert "= 8 paid AI calls" in capsys.readouterr().out
    assert [request["model"] for request in ai.requests[:4]] == ["model-a"] * 2 + ["model-b"] * 2
    [path] = folder.glob("results-*.csv")
    with path.open(newline="") as file:
        rows = list(csv.DictReader(file))
    assert len(rows) == 8
    first = rows[0]
    assert (first["verdict"], first["score"], first["difference"]) == ("ok", "80", "5")
    assert (first["input_tokens"], first["output_tokens"]) == ("3000", "200")
    assert float(first["seconds"]) >= 0
    assert (rows[1]["verdict"], rows[1]["score"]) == ("not_food", "")
    assert rows[2]["verdict"] == "error" and "status_code=400" in rows[2]["error"]
    assert_no_game_state()
    assert not ScoringUsage.objects.exists()


def test_evaluate_scorer_asks_first_and_checks_the_list(ai, folder, monkeypatch):
    monkeypatch.setattr("builtins.input", lambda prompt: "no")
    with pytest.raises(CommandError, match="Cancelled"):
        call_command("evaluate_scorer", folder)

    (folder / "photos.csv").write_text(
        "file,dish_id,expected_verdict,my_score\na.jpg,nope,ok,75\ngone.jpg,nope,ok,75\n"
    )
    with pytest.raises(CommandError, match="no dish 'nope'"):
        call_command("evaluate_scorer", folder)
    assert not ai.requests
    assert not list(folder.glob("results-*"))
