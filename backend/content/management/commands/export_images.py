from pathlib import Path, PurePosixPath

from django.core.management.base import BaseCommand, CommandError

from content.images import is_upload
from content.management.common import add_selection, announce, new_files, selection


class Command(BaseCommand):
    help = (
        "Download the recipe photos to a folder, with the names that import_images expects: "
        "<dishId>, <dishId>-step-<n> and <dishId>-ref-<n>. Never the players' photos."
    )

    def add_arguments(self, parser):
        parser.add_argument("--out", type=Path, required=True)
        add_selection(parser)

    def handle(self, *args, out, country, dish, **options):
        announce(self, storage=True)
        _, dishes = selection(country, dish)
        photos, urls = {}, 0
        for item in dishes.order_by("pk").prefetch_related("steps", "reference_photos"):
            references = sorted(item.reference_photos.all(), key=lambda photo: photo.pk)
            for name, row in [
                (item.pk, item),
                *((f"{item.pk}-step-{n}", row) for n, row in enumerate(item.steps.all(), start=1)),
                *((f"{item.pk}-ref-{n}", row) for n, row in enumerate(references, start=1)),
            ]:
                if is_upload(row.image):
                    photos[name] = row.image
                elif row.image:
                    urls += 1
        new_files(out, photos, by_stem=True)

        out.mkdir(parents=True, exist_ok=True)
        failed = []
        for name, photo in photos.items():
            try:
                with photo.storage.open(photo.name) as file:
                    data = file.read()
            except FileNotFoundError:
                failed.append(f"{name}: {photo.name} is not in the storage")
                continue
            (out / f"{name}{PurePosixPath(photo.name).suffix}").write_bytes(data)
        if urls:
            self.stdout.write(f"{urls} photos are links to other sites: export_content has them.")
        for line in failed:
            self.stdout.write(self.style.WARNING(line))
        self.stdout.write(f"Exported {len(photos) - len(failed)} photos to {out}.")
        if failed:
            raise CommandError(f"{len(failed)} photos could not be exported.")
