import re
from pathlib import Path

from django.core.exceptions import ValidationError
from django.core.files import File
from django.core.management.base import BaseCommand, CommandError

from content.images import process_image
from content.models import Dish, ReferencePhoto

EXTENSIONS = {".jpg", ".jpeg", ".png", ".webp"}
NUMBERED = re.compile(r"(?P<dish>.+)-(?P<kind>step|ref)-(?P<number>\d+)")


class Command(BaseCommand):
    help = (
        "Upload recipe photos from a folder: <dishId>.jpg, <dishId>-step-<n>.jpg and "
        "<dishId>-ref-<n>.jpg (also .png and .webp). They are resized as in the admin and "
        "replace the current photo; unchanged photos are skipped. <n> of a step is its order. "
        "<n> of a reference photo is its position on the dish page; the next free one adds it."
    )

    def add_arguments(self, parser):
        parser.add_argument("folder", type=Path)
        parser.add_argument("--dry-run", action="store_true", help="Only say what would happen.")

    def handle(self, *args, folder, dry_run, **options):
        if not folder.is_dir():
            raise CommandError(f"{folder} is not a folder.")
        self.references = {}
        uploaded, unchanged, unmatched, failed, seen = 0, 0, [], [], {}
        for file in sorted(folder.iterdir(), key=natural_order):
            if not file.is_file():
                continue
            row, problem = self.find_row(file)
            if problem:
                unmatched.append(f"{file.name}: {problem}")
                continue
            target = file.stem.lower()
            if target in seen:
                failed.append(f"{file.name}: same photo as {seen[target]}, which was used")
                continue
            seen[target] = file.name

            try:
                with file.open("rb") as source:
                    image = process_image(File(source))
            except ValidationError as error:
                failed.append(f"{file.name}: {error.message}")
                continue
            if is_current(row.image, image):
                unchanged += 1
                continue
            action = "replaces" if row.image else "new"
            if not dry_run:
                row.image = image
                row.save(update_fields=["image"] if row.pk else None)
            uploaded += 1
            self.stdout.write(f"{file.name}: {action}")

        for title, lines in [("No dish or step", unmatched), ("Not uploaded", failed)]:
            if lines:
                self.stdout.write(self.style.WARNING(f"{title}:"))
                for line in lines:
                    self.stdout.write(f"  {line}")
        verb = "Would upload" if dry_run else "Uploaded"
        self.stdout.write(f"{verb} {uploaded}, unchanged {unchanged}.")
        if failed:
            raise CommandError(f"{len(failed)} files could not be used.")

    def find_row(self, file):
        """The dish, step or reference photo that the file name means, or why there is none."""
        if file.suffix.lower() not in EXTENSIONS:
            return None, "not a .jpg, .png or .webp file"
        if dish := Dish.objects.filter(pk=file.stem).first():
            return dish, None
        match = NUMBERED.fullmatch(file.stem)
        dish = match and Dish.objects.filter(pk=match["dish"]).first()
        if not dish:
            return None, "no dish with this id"
        number = int(match["number"])
        if match["kind"] == "step":
            step = dish.steps.filter(order=number).first()
            return step, None if step else f"{dish.pk} has no step {number}"

        # Kept between files, so that a dry run also counts the photos it would add.
        photos = self.references.setdefault(dish.pk, list(dish.reference_photos.order_by("pk")))
        if number == len(photos) + 1:
            photos.append(ReferencePhoto(dish=dish))
        if not 1 <= number <= len(photos):
            return None, f"{dish.pk} has {len(photos)} reference photos, so the next is " + str(
                len(photos) + 1
            )
        return photos[number - 1], None


def natural_order(file):
    """ref-2 before ref-10."""
    return [int(part) if part.isdigit() else part for part in re.split(r"(\d+)", file.name)]


def is_current(current, image) -> bool:
    """The name holds a hash of the content. The file may be missing after changing storage."""
    digest = Path(image.name).stem
    return bool(current) and f"-{digest}" in current.name and current.storage.exists(current.name)
