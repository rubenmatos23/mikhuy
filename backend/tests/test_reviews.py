import pytest
from django.urls import reverse

from accounts.models import Player
from game.models import DishProgress, ManualReview
from game.services import ReviewAlreadyDecided, approve_review, reject_review, request_review
from tests.factories import AttemptFactory, PlayerFactory


def url(attempt):
    return f"/api/v1/attempts/{attempt.public_id}/review"


@pytest.fixture
def staff(db):
    return Player.objects.create_superuser("staff", password="staff-password")


@pytest.fixture
def review(player, make_photo):
    return request_review(AttemptFactory(player=player, ai_score=40, photo=make_photo()))


@pytest.fixture
def queue(db):
    return reverse("admin:game_manualreview_changelist")


def test_only_one_pending_review_per_player(api, player, client_for):
    first, second = AttemptFactory.create_batch(2, player=player, ai_score=40)

    response = api.post(url(first))
    assert response.status_code == 201
    review = ManualReview.objects.get()
    assert response.json() == {"version": 1, "reviewId": review.public_id, "status": "pending"}
    assert api.post(url(second)).status_code == 409
    assert api.post(url(first)).status_code == 409

    other = PlayerFactory()
    assert client_for(other).post(url(AttemptFactory(player=other))).status_code == 201


def test_a_new_review_is_possible_after_the_verdict(api, player, review, staff):
    reject_review(review, staff)
    assert api.post(url(review.attempt)).status_code == 409  # One verdict per attempt.
    assert api.post(url(AttemptFactory(player=player))).status_code == 201


def test_attempts_of_others_cannot_be_reviewed(api):
    assert api.post(url(AttemptFactory())).status_code == 404


def test_approval_updates_attempt_and_progress(review, staff):
    approve_review(review, staff, 65)

    review = ManualReview.objects.get()
    assert (review.status, review.verdict_score, review.reviewer) == ("approved", 65, staff)
    assert review.decided_at
    assert (review.attempt.ai_score, review.attempt.final_score) == (40, 65)
    progress = DishProgress.objects.get(player=review.player, dish=review.attempt.dish)
    assert progress.best_score == 65
    assert progress.counts
    with pytest.raises(ReviewAlreadyDecided):
        reject_review(review, staff)


def test_rejection_keeps_the_ai_score(review, staff):
    reject_review(review, staff)

    review = ManualReview.objects.get()
    assert (review.status, review.verdict_score) == ("rejected", None)
    assert review.attempt.final_score == 40
    assert DishProgress.objects.get().best_score == 40


def test_admin_queue_approves_with_a_score(client, review, staff, queue):
    client.force_login(staff)
    image_url = reverse("admin:game_manualreview_image", args=[review.pk, "photo"])
    assert image_url in client.get(queue).content.decode()
    image = client.get(image_url)
    assert (image.status_code, image["Content-Type"]) == (200, "image/jpeg")
    assert b"".join(image.streaming_content)

    action = {"action": "approve_with_score", "_selected_action": [review.pk]}
    assert "Your score" in client.post(queue, action).content.decode()
    field = f"{review.public_id}-score"
    client.post(queue, {**action, "apply": "1", field: "101"})
    review.refresh_from_db()
    assert review.status == "pending"

    client.post(queue, {**action, "apply": "1", field: "70"})
    review.refresh_from_db()
    assert (review.status, review.verdict_score, review.reviewer) == ("approved", 70, staff)
    assert image_url not in client.get(queue).content.decode()
    assert image_url in client.get(queue, {"status": "all"}).content.decode()


def test_admin_queue_rejects(client, review, staff, queue):
    client.force_login(staff)
    client.post(queue, {"action": "reject", "_selected_action": [review.pk]})
    review.refresh_from_db()
    assert review.status == "rejected"


def test_review_photos_are_staff_only(client, review):
    image_url = reverse("admin:game_manualreview_image", args=[review.pk, "photo"])
    assert client.get(image_url).status_code == 302
