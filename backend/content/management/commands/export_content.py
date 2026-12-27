from pathlib import Path

from django.core.management.base import BaseCommand
from django.db.models import F

from content.images import is_upload
from content.management.common import add_selection, announce, new_files, selection
from content.recipe_files import write_files


class Command(BaseCommand):
    help = (
        "Write countries and recipes to a new folder, in the format of the app's content files. "
        "Unpublished content is included. Edit the files, then use import_content --from."
    )

    def add_arguments(self, parser):
        parser.add_argument("--out", type=Path, required=True)
        add_selection(parser)

    def handle(self, *args, out, country, dish, **options):
        announce(self)
        countries, dishes = selection(country, dish)
        countries = countries.order_by(F("continent__order"), "name")
        dishes = list(
            dishes.order_by("country", "order", "pk").prefetch_related(
                "ingredients", "tools", "steps__step_ingredients__ingredient"
            )
        )
        files = write_files(countries, dishes)
        new_files(out, files)
        for name, text in files.items():
            path = out / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding="utf-8", newline="\n")

        hidden = [f"country {item.pk}" for item in countries if not item.published]
        hidden += [f"dish {item.pk}" for item in dishes if not item.published]
        if hidden:
            self.stdout.write("Unpublished:")
            for line in hidden:
                self.stdout.write(f"  {line}")
        steps = [step for item in dishes for step in item.steps.all()]
        if any(is_upload(row.image) for row in [*dishes, *steps]):
            self.stdout.write("Uploaded photos are not in these files: use export_images.")
        if videos := sum(is_upload(step.video) for step in steps):
            self.stdout.write(self.style.WARNING(f"{videos} uploaded videos are not exported."))
        self.stdout.write(
            self.style.SUCCESS(
                f"Exported {len(countries)} countries and {len(dishes)} dishes to {out}."
            )
        )
