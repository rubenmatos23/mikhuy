import django.db.models.deletion
from django.conf import settings
from django.db import migrations, models


class Migration(migrations.Migration):
    """The monthly rows stay, dated on the first day of their month: sums per month still hold."""

    dependencies = [
        migrations.swappable_dependency(settings.AUTH_USER_MODEL),
        ("game", "0002_attempt_photo_storage"),
    ]

    operations = [
        migrations.RemoveConstraint(model_name="scoringusage", name="unique_scoring_month"),
        migrations.RenameField(model_name="scoringusage", old_name="month", new_name="date"),
        migrations.AlterField(
            model_name="scoringusage",
            name="date",
            field=models.DateField(
                help_text="Local date. Until December 2026: first day of the month."
            ),
        ),
        migrations.AlterField(
            model_name="scoringusage",
            name="count",
            field=models.PositiveIntegerField(
                default=0, help_text="Every AI call, also retakes and errors."
            ),
        ),
        migrations.AddField(
            model_name="scoringusage",
            name="scorings",
            field=models.PositiveIntegerField(default=0, help_text="Saved scores."),
        ),
        migrations.AddField(
            model_name="scoringusage",
            name="retakes",
            field=models.PositiveIntegerField(
                default=0, help_text="Retake answers, also for duplicate photos."
            ),
        ),
        migrations.AddConstraint(
            model_name="scoringusage",
            constraint=models.UniqueConstraint(
                fields=("player", "date"), name="unique_scoring_date"
            ),
        ),
        migrations.AlterField(
            model_name="attempt",
            name="photo_hash",
            field=models.CharField(
                blank=True, help_text="Perceptual hash, for the duplicate check.", max_length=64
            ),
        ),
        migrations.CreateModel(
            name="ScoringReservation",
            fields=[
                (
                    "id",
                    models.BigAutoField(
                        auto_created=True, primary_key=True, serialize=False, verbose_name="ID"
                    ),
                ),
                ("date", models.DateField(help_text="Local date of the attempt.")),
                ("created_at", models.DateTimeField()),
                (
                    "player",
                    models.ForeignKey(
                        on_delete=django.db.models.deletion.CASCADE,
                        related_name="+",
                        to=settings.AUTH_USER_MODEL,
                    ),
                ),
            ],
        ),
    ]
