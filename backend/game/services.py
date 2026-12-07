"""Everything that changes game state. Each function is one transaction.

Functions that touch a player's progress lock the player row first, so that two uploads, or an
upload and a review verdict, cannot overwrite each other.
"""

from django.db import IntegrityError, transaction
from django.db.models import F
from django.utils import timezone

from accounts.models import Player
from game.models import Attempt, DishProgress, ManualReview, ScoringUsage, Streak
from game.scoring import get_scorer


class ReviewNotAllowed(Exception):
    """The player has a pending review, or this attempt was already reviewed."""


class ReviewAlreadyDecided(Exception):
    pass


def submit_attempt(player, dish, photo) -> Attempt:
    """Score a photo and record the attempt. `photo` is an uploaded file."""
    created_at = timezone.now()
    # Scoring is slow, so it runs before the transaction.
    result = get_scorer().score(photo.read(), dish, list(dish.reference_photos.all()))
    photo.seek(0)

    attempt = Attempt(
        player=player,
        dish=dish,
        photo=photo,
        ai_score=result.score,
        final_score=result.score,
        breakdown={
            "resemblance": result.resemblance,
            "presentation": result.presentation,
            "doneness": result.doneness,
        },
        compliment=result.compliment,
        tip=result.tip,
        ai_model=result.model,
        created_at=created_at,
        local_date=player.local_date(created_at),
    )
    try:
        with transaction.atomic():
            lock_player(player.pk)
            attempt.save()
            refresh_dish_progress(player, dish)

            streak, _ = Streak.objects.get_or_create(player=player)
            streak.record(attempt.local_date)
            streak.save()

            usage, _ = ScoringUsage.objects.get_or_create(
                player=player, month=attempt.local_date.replace(day=1)
            )
            ScoringUsage.objects.filter(pk=usage.pk).update(count=F("count") + 1)
    except Exception:
        if attempt.photo._committed:  # The file was written but its row was rolled back.
            attempt.photo.storage.delete(attempt.photo.name)
        raise
    return attempt


def request_review(attempt: Attempt) -> ManualReview:
    try:
        with transaction.atomic():
            return ManualReview.objects.create(attempt=attempt, player=attempt.player)
    except IntegrityError as error:
        raise ReviewNotAllowed from error


def approve_review(review: ManualReview, reviewer, score: int) -> ManualReview:
    return _decide(review, reviewer, ManualReview.Status.APPROVED, score)


def reject_review(review: ManualReview, reviewer) -> ManualReview:
    """The AI score stands."""
    return _decide(review, reviewer, ManualReview.Status.REJECTED, None)


@transaction.atomic
def _decide(review, reviewer, status, score):
    player = lock_player(review.player_id)
    review = ManualReview.objects.select_for_update().get(pk=review.pk)
    if review.status != ManualReview.Status.PENDING:
        raise ReviewAlreadyDecided
    review.status = status
    review.verdict_score = score
    review.reviewer = reviewer
    review.decided_at = timezone.now()
    review.save()

    attempt = review.attempt
    attempt.final_score = attempt.ai_score if score is None else score
    attempt.save(update_fields=["final_score"])
    refresh_dish_progress(player, attempt.dish)
    return review


def lock_player(pk) -> Player:
    return Player.objects.select_for_update().get(pk=pk)


def refresh_dish_progress(player, dish) -> DishProgress:
    """Point the progress at the best attempt; the earliest one wins a tie."""
    best = player.attempts.filter(dish=dish).order_by("-final_score", "created_at", "pk").first()
    progress, _ = DishProgress.objects.update_or_create(
        player=player,
        dish=dish,
        defaults={
            "best_attempt": best,
            "best_score": best.final_score,
            "cooked_at": best.local_date,
        },
    )
    return progress
