from datetime import timedelta
from pathlib import Path

from django.conf import settings
from django.core.files.storage import storages
from django.db import models, transaction
from django.db.models import Q
from django.db.models.signals import post_delete
from django.dispatch import receiver
from django.utils import timezone

from accounts.public_ids import PublicIdModel
from game.weeks import week_start


def attempts_storage():
    """A callable, so that migrations name this function and not the storage's credentials."""
    return storages["attempts"]


def attempt_photo_path(attempt, filename):
    extension = Path(filename).suffix or ".jpg"
    return f"attempts/{attempt.player.public_id}/{attempt.public_id}{extension}"


class Attempt(PublicIdModel):
    PUBLIC_ID_PREFIX = "att"

    player = models.ForeignKey(
        settings.AUTH_USER_MODEL, on_delete=models.CASCADE, related_name="attempts"
    )
    dish = models.ForeignKey("content.Dish", on_delete=models.PROTECT, related_name="attempts")
    photo = models.ImageField(storage=attempts_storage, upload_to=attempt_photo_path, blank=True)
    photo_hash = models.CharField(
        max_length=64, blank=True, help_text="Perceptual hash, for the duplicate check."
    )
    ai_score = models.PositiveSmallIntegerField()
    breakdown = models.JSONField()
    compliment = models.TextField()
    tip = models.TextField()
    final_score = models.PositiveSmallIntegerField(help_text="AI score or reviewer's verdict.")
    ai_model = models.CharField(max_length=100)
    created_at = models.DateTimeField(default=timezone.now)
    local_date = models.DateField(help_text="Date of the attempt where the player was.")

    class Meta:
        ordering = ["-created_at"]

    def __str__(self):
        return self.public_id

    @property
    def counts(self) -> bool:
        return self.final_score >= settings.PASSING_SCORE


@receiver(post_delete, sender=Attempt)
def delete_photo(instance, **kwargs):
    """Deleting a player deletes their photos too (GDPR, store rules)."""
    if instance.photo:
        storage, name = instance.photo.storage, instance.photo.name
        transaction.on_commit(lambda: storage.delete(name))


class DishProgress(models.Model):
    """Best result per dish. Home, settings and passport read only this."""

    player = models.ForeignKey(
        settings.AUTH_USER_MODEL, on_delete=models.CASCADE, related_name="dish_progress"
    )
    dish = models.ForeignKey("content.Dish", on_delete=models.PROTECT, related_name="+")
    best_attempt = models.ForeignKey(Attempt, on_delete=models.CASCADE, related_name="+")
    best_score = models.PositiveSmallIntegerField()
    cooked_at = models.DateField(help_text="Local date of the best attempt.")

    class Meta:
        verbose_name_plural = "dish progress"
        constraints = [
            models.UniqueConstraint(fields=["player", "dish"], name="unique_dish_progress")
        ]

    def __str__(self):
        return f"{self.player}: {self.dish_id} {self.best_score}"

    @property
    def counts(self) -> bool:
        return self.best_score >= settings.PASSING_SCORE


class ManualReview(PublicIdModel):
    PUBLIC_ID_PREFIX = "rev"

    class Status(models.TextChoices):
        PENDING = "pending"
        APPROVED = "approved"
        REJECTED = "rejected"

    attempt = models.OneToOneField(Attempt, on_delete=models.CASCADE, related_name="review")
    player = models.ForeignKey(
        settings.AUTH_USER_MODEL, on_delete=models.CASCADE, related_name="reviews"
    )
    status = models.CharField(max_length=10, choices=Status, default=Status.PENDING)
    verdict_score = models.PositiveSmallIntegerField(null=True, blank=True)
    reviewer = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        null=True,
        blank=True,
        on_delete=models.SET_NULL,
        related_name="+",
    )
    requested_at = models.DateTimeField(default=timezone.now)
    decided_at = models.DateTimeField(null=True, blank=True)

    class Meta:
        ordering = ["requested_at"]
        constraints = [
            models.UniqueConstraint(
                fields=["player"],
                condition=Q(status="pending"),
                name="one_pending_review_per_player",
            )
        ]

    def __str__(self):
        return self.public_id


class Streak(models.Model):
    """Consecutive weeks (Sunday-Saturday) with at least one attempt."""

    player = models.OneToOneField(
        settings.AUTH_USER_MODEL, on_delete=models.CASCADE, related_name="streak"
    )
    weeks = models.PositiveIntegerField(default=0)
    last_week = models.DateField(
        null=True, blank=True, help_text="The Sunday that starts the last week with an attempt."
    )

    def __str__(self):
        return f"{self.player}: {self.weeks}"

    def record(self, local_date):
        """Count an attempt made on this date. Does not save."""
        week = week_start(local_date)
        if self.last_week and week <= self.last_week:
            return  # Same week, or a week earlier after travelling west.
        follows = self.last_week == week - timedelta(weeks=1)
        self.weeks = self.weeks + 1 if follows else 1
        self.last_week = week

    def current_weeks(self, today) -> int:
        """The streak as of today: lost once a whole week went by without an attempt."""
        if not self.last_week or self.last_week < week_start(today) - timedelta(weeks=1):
            return 0
        return self.weeks


class ScoringUsage(models.Model):
    """What a player used on one local day. A month is the sum of its days."""

    player = models.ForeignKey(
        settings.AUTH_USER_MODEL, on_delete=models.CASCADE, related_name="scoring_usage"
    )
    date = models.DateField(help_text="Local date. Until December 2026: first day of the month.")
    count = models.PositiveIntegerField(
        default=0, help_text="Every AI call, also retakes and errors."
    )
    scorings = models.PositiveIntegerField(default=0, help_text="Saved scores.")
    retakes = models.PositiveIntegerField(
        default=0, help_text="Retake answers, also for duplicate photos."
    )

    class Meta:
        verbose_name_plural = "scoring usage"
        constraints = [
            models.UniqueConstraint(fields=["player", "date"], name="unique_scoring_date")
        ]

    def __str__(self):
        return f"{self.player}: {self.date} {self.count}"


class ScoringReservation(models.Model):
    """A photo that is with the AI now. It holds a place in the daily limits until it is done."""

    player = models.ForeignKey(settings.AUTH_USER_MODEL, on_delete=models.CASCADE, related_name="+")
    date = models.DateField(help_text="Local date of the attempt.")
    created_at = models.DateTimeField()

    def __str__(self):
        return f"{self.player}: {self.created_at}"
