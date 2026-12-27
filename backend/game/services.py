"""Everything that changes game state. Each function is one transaction.

Functions that touch a player's progress lock the player row first, so that two uploads, or an
upload and a review verdict, cannot overwrite each other.
"""

from django.db import IntegrityError, transaction
from django.db.models import F
from django.utils import timezone

from accounts.models import Player
from game.models import Attempt, DishProgress, ManualReview, ScoringUsage, Streak
from game.scoring import SimulatedScorer, get_scorer


class ReviewNotAllowed(Exception):
    """The player has a pending review, or this attempt was already reviewed."""


class ReviewAlreadyDecided(Exception):
    pass


def submit_attempt(player, dish, photo=None, simulated_score=None) -> Attempt:
    """Score a photo and record the attempt. `photo` is an uploaded file.

    With a `simulated_score` (testing only) there is no AI call and the photo is optional.
    """
    simulated = simulated_score is not None
    if photo is None and not simulated:
        raise ValueError("Only a simulated attempt can do without a photo.")
    created_at = timezone.now()
    # Scoring is slow, so it runs before the transaction.
    scorer = SimulatedScorer(simulated_score) if simulated else get_scorer()
    result = scorer.score(photo.read() if photo else b"", dish, list(dish.reference_photos.all()))
    if photo:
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

            if not simulated:
                usage, _ = ScoringUsage.objects.get_or_create(
                    player=player, month=attempt.local_date.replace(day=1)
                )
                ScoringUsage.objects.filter(pk=usage.pk).update(count=F("count") + 1)
    except Exception:
        if (
            attempt.photo and attempt.photo._committed
        ):  # The file was written but its row was rolled back.
            attempt.photo.storage.delete(attempt.photo.name)
        raise
    return attempt


@transaction.atomic
def delete_attempts(attempts) -> None:
    """Delete a queryset of attempts; the best attempt that is left becomes the dish progress.

    The streak stays: it does not keep the weeks it was made of.
    """
    attempts = list(attempts.select_related("dish"))
    players = {pk: lock_player(pk) for pk in sorted({a.player_id for a in attempts})}
    dishes = {(attempt.player_id, attempt.dish_id): attempt.dish for attempt in attempts}
    # Takes the progress along where one of these was the best attempt.
    Attempt.objects.filter(pk__in=[attempt.pk for attempt in attempts]).delete()
    for (player_id, _), dish in dishes.items():
        player = players[player_id]
        if player.attempts.filter(dish=dish).exists():
            refresh_dish_progress(player, dish)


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
