from datetime import UTC, date, datetime, time
from io import BytesIO

from django.conf import settings
from django.core.files.base import ContentFile
from django.core.management import call_command
from django.core.management.base import BaseCommand, CommandError
from django.db import transaction
from PIL import Image
from rest_framework.authtoken.models import Token

from accounts.models import Player, Preferences, SocialIdentity
from content.models import Country, Dish
from game.models import Attempt, ManualReview, Streak
from game.services import refresh_dish_progress
from game.weeks import week_start

# Scores and dates of the app's sample files (shared/.../files/api): 15 dishes that count,
# average 80, best 91.
ATTEMPTS = [
    ("per-ceviche", 91, date(2026, 11, 10)),
    ("per-lomo-saltado", 84, date(2026, 11, 12)),
    ("ita-carbonara", 82, date(2026, 11, 14)),
    ("cze-gulas", 81, date(2026, 11, 15)),
    ("per-aji-de-gallina", 72, date(2026, 11, 16)),
    ("per-causa-limena", 88, date(2026, 11, 19)),
    ("per-papa-huancaina", 79, date(2026, 11, 21)),
    ("ita-tiramisu", 76, date(2026, 11, 22)),
    ("cze-veproknedlozelo", 74, date(2026, 11, 23)),
    ("mex-tacos-al-pastor", 78, date(2026, 11, 24)),
    ("mex-guacamole", 85, date(2026, 11, 26)),
    ("cze-smazeny-syr", 90, date(2026, 11, 28)),
    ("ita-risotto-milanese", 42, date(2026, 11, 29)),
    ("mex-chilaquiles", 64, date(2026, 12, 1)),
    ("cze-bramboraky", 69, date(2026, 12, 2)),
    ("jpn-miso-soup", 87, date(2026, 12, 4)),
]
# A later, worse ceviche: the one waiting for a manual review.
REVIEWED_ATTEMPT = ("per-ceviche", 44, date(2026, 12, 3))


class Command(BaseCommand):
    help = "Create (or reset) a demo player with the progress of docs/api and print its token."

    def add_arguments(self, parser):
        parser.add_argument(
            "--force", action="store_true", help="Allow it when DJANGO_DEBUG is off (staging)."
        )

    @transaction.atomic
    def handle(self, *args, force, **options):
        if not (settings.DEBUG or force):
            raise CommandError("DJANGO_DEBUG is off. Use --force if this is not production.")

        needed = {dish_id for dish_id, _, _ in ATTEMPTS}
        if Dish.objects.filter(pk__in=needed).count() < len(needed):
            # Only adds what is missing. This command has its own guard, so do not ask again.
            call_command("import_content", yes=True, stdout=self.stdout)
        create_france()

        player = reset_player()
        for dish_id, score, day in ATTEMPTS:
            create_attempt(player, dish_id, score, day)
        attempt = create_attempt(player, *REVIEWED_ATTEMPT, photo=sample_photo())
        ManualReview.objects.create(attempt=attempt, player=player, requested_at=attempt.created_at)
        # Set directly, so the streak is 3 whenever the command runs.
        Streak.objects.update_or_create(
            player=player, defaults={"weeks": 3, "last_week": week_start(player.local_date())}
        )

        token, _ = Token.objects.get_or_create(user=player)
        self.stdout.write(self.style.SUCCESS(f"Demo player {player.public_id} is ready."))
        self.stdout.write(f"Authorization: Token {token.key}")
        if not settings.ALLOW_DEV_TOKENS:
            self.stdout.write("The API refuses this token until ALLOW_DEV_TOKENS=True is set.")


def create_france():
    """The contract lists France as not started, but it has no recipes yet: use placeholders."""
    if Country.objects.filter(pk="FRA").exists():
        return
    france = Country.objects.create(
        code="FRA", name="France", continent_id="europe", published=True
    )
    for number in range(1, settings.DISHES_PER_COUNTRY + 1):
        Dish.objects.create(
            id=f"fra-demo-{number}",
            country=france,
            order=number,
            name=f"Demo dish {number}",
            published=True,
        )


def reset_player():
    player, created = Player.objects.update_or_create(
        username="demo",
        defaults={
            "display_name": "Demo player",
            "email": "demo@example.com",
            "date_joined": datetime(2026, 11, 9, 12, tzinfo=UTC),
            "xp": 95,
            "level": 2,
            "time_zone": "UTC",
        },
    )
    if created:
        player.set_unusable_password()
        player.save()
    player.attempts.all().delete()  # Takes progress, reviews and photos with it.
    Preferences.objects.get_or_create(player=player)
    SocialIdentity.objects.update_or_create(
        provider="google", subject="demo", defaults={"player": player, "email": player.email}
    )
    return player


def create_attempt(player, dish_id, score, day, photo=""):
    attempt = Attempt.objects.create(
        player=player,
        dish_id=dish_id,
        photo=photo,
        ai_score=score,
        final_score=score,
        breakdown={"resemblance": score, "presentation": score, "doneness": score},
        compliment="Looks made with care.",
        tip="Take the photo in daylight.",
        ai_model="demo",
        created_at=datetime.combine(day, time(19), tzinfo=UTC),
        local_date=day,
    )
    refresh_dish_progress(player, attempt.dish)
    return attempt


def sample_photo():
    buffer = BytesIO()
    Image.new("RGB", (640, 480), "#2EC4B6").save(buffer, "JPEG")
    return ContentFile(buffer.getvalue(), "photo.jpg")
