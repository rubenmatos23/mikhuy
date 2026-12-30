"""Everything that changes game state. Each function is one transaction, except `submit_attempt`.

Functions that touch a player's progress lock the player row first, so that two uploads, or an
upload and a review verdict, cannot overwrite each other.
"""

import logging
from datetime import UTC, datetime, time, timedelta
from zoneinfo import ZoneInfo

from django.conf import settings
from django.db import IntegrityError, transaction
from django.utils import timezone

from accounts.models import Player
from game.models import (
    Attempt,
    DishProgress,
    ManualReview,
    ScoringReservation,
    ScoringUsage,
    Streak,
)
from game.photos import MAX_HASH_DISTANCE, perceptual_hash
from game.scoring import RetakeNeeded, SimulatedScorer, get_scorer

logger = logging.getLogger(__name__)

# Longer than any request can take (gunicorn's --timeout): what is older was left by a crash.
RESERVATION_LIFETIME = timedelta(minutes=3)


class ScoringLimitReached(Exception):
    """The player had all the scored photos of today."""


class RetakeLimitReached(Exception):
    """The player had all the retake answers of today."""

    def __init__(self, resets_at: datetime):
        super().__init__(resets_at)
        self.resets_at = resets_at


class ReviewNotAllowed(Exception):
    """The player has a pending review, or this attempt was already reviewed."""


class ReviewAlreadyDecided(Exception):
    pass


def submit_attempt(player, dish, photo=None, simulated_score=None) -> Attempt:
    """Score a photo and record the attempt. `photo` is an uploaded file.

    Raises `RetakeNeeded`, `ScoringUnavailable`, `ScoringLimitReached`, `RetakeLimitReached`, or
    `ValidationError` for a photo that cannot be decoded. No attempt is saved then.

    With a `simulated_score` (testing only) there is no AI call, the photo is optional, and the
    limits and the duplicate check do not apply.
    """
    simulated = simulated_score is not None
    if photo is None and not simulated:
        raise ValueError("Only a simulated attempt can do without a photo.")
    created_at = timezone.now()
    if simulated:
        result = SimulatedScorer(simulated_score).score(b"", dish, [])
        return _save_attempt(player, dish, photo, result, created_at)

    scorer = get_scorer()
    photo.seek(0)
    content = photo.read()
    photo.seek(0)
    photo_hash = perceptual_hash(content)
    try:
        reservation = _reserve_scoring(player, created_at, photo_hash)
        try:
            # Slow, so no transaction is open here.
            result = scorer.score(content, dish, list(dish.reference_photos.order_by("pk")))
            return _save_attempt(player, dish, photo, result, created_at, photo_hash, reservation)
        except RetakeNeeded:
            _count_retake(player, reservation)
            raise
        except BaseException:
            reservation.delete()
            raise
    except RetakeNeeded as retake:
        logger.info("Retake needed: %s", retake.reason)
        raise


def _reserve_scoring(player, moment, photo_hash) -> ScoringReservation:
    """Check the limits and the photo, and keep a place in both limits during the AI call.

    A photo that is being scored may still become a score or a retake, so it counts for both.
    """
    today = player.local_date(moment)
    with transaction.atomic():
        plan = lock_player(player.pk).plan
        reservations = ScoringReservation.objects.filter(player=player)
        reservations.filter(created_at__lt=moment - RESERVATION_LIFETIME).delete()
        busy = reservations.filter(date=today).count()
        usage, _ = ScoringUsage.objects.get_or_create(player=player, date=today)
        if usage.scorings + busy >= daily_scoring_limit(plan):
            raise ScoringLimitReached
        if usage.retakes + busy >= settings.RETAKE_LIMIT_PER_DAY:
            raise RetakeLimitReached(next_local_midnight(player, today))
        duplicate = _is_duplicate(photo_hash)
        if duplicate:
            usage.retakes += 1
        else:
            usage.count += 1
            reservation = ScoringReservation.objects.create(
                player=player, date=today, created_at=moment
            )
        usage.save()
    if duplicate:  # Outside the transaction, which would forget the retake.
        raise RetakeNeeded("duplicate_photo")
    return reservation


def daily_scoring_limit(plan) -> int:
    if plan == Player.Plan.PREMIUM:
        return settings.SCORING_DAILY_LIMIT_PREMIUM
    return settings.SCORING_DAILY_LIMIT_FREE


def next_local_midnight(player, today) -> datetime:
    midnight = datetime.combine(today + timedelta(days=1), time(), ZoneInfo(player.time_zone))
    return midnight.astimezone(UTC)


def _is_duplicate(photo_hash) -> bool:
    """Did any player already get a score for this photo, or for a copy of it?"""
    return Attempt.objects.extra(
        where=[
            "photo_hash <> '' AND bit_count("
            "('x' || photo_hash)::bit(256) # ('x' || %s::text)::bit(256)) <= %s"
        ],
        params=[photo_hash, MAX_HASH_DISTANCE],
    ).exists()


@transaction.atomic
def _count_retake(player, reservation):
    lock_player(player.pk)
    usage = ScoringUsage.objects.get(player=player, date=reservation.date)
    usage.retakes += 1
    usage.save()
    reservation.delete()


def _save_attempt(
    player, dish, photo, result, created_at, photo_hash="", reservation=None
) -> Attempt:
    attempt = Attempt(
        player=player,
        dish=dish,
        photo=photo,
        photo_hash=photo_hash,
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

            if reservation:
                usage = ScoringUsage.objects.get(player=player, date=reservation.date)
                usage.scorings += 1
                usage.save()
                ScoringReservation.objects.filter(pk=reservation.pk).delete()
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
