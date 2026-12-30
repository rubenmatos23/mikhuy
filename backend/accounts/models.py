from datetime import date, datetime
from zoneinfo import ZoneInfo

from django.contrib.auth.models import AbstractUser
from django.db import models
from django.utils import timezone

from accounts.public_ids import PublicIdCounter, PublicIdModel

__all__ = ["Player", "Preferences", "PublicIdCounter", "SocialIdentity"]


class Player(PublicIdModel, AbstractUser):
    """A player or a staff member. Only staff have passwords; players will use Google / Apple."""

    PUBLIC_ID_PREFIX = "u"

    class Visibility(models.TextChoices):
        PRIVATE = "private"
        PUBLIC = "public"

    class Plan(models.TextChoices):
        FREE = "free"
        PREMIUM = "premium"

    display_name = models.CharField(max_length=100, blank=True)
    avatar_url = models.URLField(max_length=500, blank=True)
    home_country = models.ForeignKey(
        "content.Country", null=True, blank=True, on_delete=models.SET_NULL, related_name="+"
    )
    profile_visibility = models.CharField(
        max_length=10, choices=Visibility, default=Visibility.PRIVATE
    )
    plan = models.CharField(max_length=10, choices=Plan, default=Plan.FREE)
    unlocked_packs = models.ManyToManyField("content.Pack", blank=True, related_name="+")
    # XP and level rules are not defined yet: nothing changes these numbers.
    xp = models.PositiveIntegerField(default=0)
    level = models.PositiveIntegerField(default=1)
    time_zone = models.CharField(
        max_length=64, default="UTC", help_text="IANA id, updated from the X-Time-Zone header."
    )

    def local_date(self, moment: datetime | None = None) -> date:
        """The date of a moment (default: now) where the player is."""
        return (moment or timezone.now()).astimezone(ZoneInfo(self.time_zone)).date()


class SocialIdentity(models.Model):
    class Provider(models.TextChoices):
        GOOGLE = "google"
        APPLE = "apple"

    player = models.ForeignKey(Player, on_delete=models.CASCADE, related_name="identities")
    provider = models.CharField(max_length=10, choices=Provider)
    subject = models.CharField(max_length=255, help_text="The provider's `sub`.")
    email = models.EmailField(blank=True)

    class Meta:
        verbose_name_plural = "social identities"
        constraints = [
            models.UniqueConstraint(fields=["provider", "subject"], name="unique_social_identity")
        ]

    def __str__(self):
        return f"{self.provider}: {self.player}"


class Preferences(models.Model):
    class Units(models.TextChoices):
        METRIC = "metric"
        IMPERIAL = "imperial"

    player = models.OneToOneField(Player, on_delete=models.CASCADE, related_name="preferences")
    language = models.CharField(max_length=10, default="en")
    units = models.CharField(max_length=10, choices=Units, default=Units.METRIC)
    default_servings = models.PositiveSmallIntegerField(default=4)
    diet = models.JSONField(default=list, blank=True)
    cooking_reminders = models.BooleanField(default=True)

    class Meta:
        verbose_name_plural = "preferences"

    def __str__(self):
        return f"Preferences of {self.player}"
