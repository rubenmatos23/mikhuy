import hashlib
import re
from pathlib import Path

from django.core.exceptions import ValidationError
from django.core.files import File
from django.core.management.base import BaseCommand, CommandError

from content.images import is_upload, process_image
from content.management.common import add_selection, add_yes, announce, confirm, selection
from content.models import Dish, ReferencePhoto

EXTENSIONS = {".jpg", ".jpeg", ".png", ".webp"}
NUMBERED = re.compile(r"(?P<dish>.+)-(?P<kind>step|ref)-(?P<number>\d+)")


class Command(BaseCommand):
    help = (
        "Upload recipe photos from a folder: <dishId>.jpg, <dishId>-step-<n>.jpg and "
        "<dishId>-ref-<n>.jpg (also .png and .webp). They are resized as in the admin and "
        "replace the current photo; unchanged photos are skipped, also those of export_images. "
        "<n> counts from 1 in the order of the dish page. For a reference photo, the next free "
        "number adds one."
    )

    def add_arguments(self, parser):
        parser.add_argument("folder", type=Path)
        add_selection(parser)
        parser.add_argument("--dry-run", action="store_true", help="Only say what would happen.")
        add_yes(parser)

    def handle(self, *args, folder, country, dish, dry_run, yes, **options):
        announce(self, storage=True)
        if not folder.is_dir():
            raise CommandError(f"{folder} is not a folder.")
        dishes = selection(country, dish)[1]
        self.selected = set(dishes.values_list("pk", flat=True)) if country or dish else None
        if not dry_run:
            confirm(yes)
        self.references = {}
        uploaded, unchanged, unmatched, failed, seen = 0, 0, [], [], {}
        for file in sorted(folder.iterdir(), key=natural_order):
            if not file.is_file():
                continue
            row, problem = self.find_row(file)
            if row is None and problem is None:
                continue  # Of a dish that is not selected.
            if problem:
                unmatched.append(f"{file.name}: {problem}")
                continue
            target = file.stem.lower()
            if target in seen:
                failed.append(f"{file.name}: same photo as {seen[target]}, which was used")
                continue
            seen[target] = file.name

            if is_current(row.image, file.read_bytes()):  # As exported: do not compress it again.
                unchanged += 1
                continue
            try:
                with file.open("rb") as source:
                    image = process_image(File(source))
            except ValidationError as error:
                failed.append(f"{file.name}: {error.message}")
                continue
            if is_current(row.image, image.read()):
                unchanged += 1
                continue
            image.seek(0)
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
        """The dish, step or reference photo that the file name means, or why there is none.

        Neither of them for a dish that is not selected.
        """
        if file.suffix.lower() not in EXTENSIONS:
            return None, "not a .jpg, .png or .webp file"
        if dish := Dish.objects.filter(pk=file.stem).first():
            return (dish, None) if self.is_selected(dish) else (None, None)
        match = NUMBERED.fullmatch(file.stem)
        dish = match and Dish.objects.filter(pk=match["dish"]).first()
        if not dish:
            return None, "no dish with this id"
        if not self.is_selected(dish):
            return None, None
        number = int(match["number"])
        if match["kind"] == "step":
            step = dict(enumerate(dish.steps.all(), start=1)).get(number)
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

    def is_selected(self, dish):
        return self.selected is None or dish.pk in self.selected


def natural_order(file):
    """ref-2 before ref-10."""
    return [int(part) if part.isdigit() else part for part in re.split(r"(\d+)", file.name)]


def is_current(current, data) -> bool:
    """Whether the stored photo is exactly this. The file may be gone after changing storage."""
    if not is_upload(current) or not current.storage.exists(current.name):
        return False
    digest = hashlib.sha256(data).hexdigest()[:12]
    if f"-{digest}" in current.name:  # The name that process_image gave it.
        return True
    if current.storage.size(current.name) != len(data):
        return False
    with current.storage.open(current.name) as file:  # Stored before names had a hash.
        return file.read() == data
