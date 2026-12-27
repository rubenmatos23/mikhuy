from django.core.management.base import BaseCommand, CommandError

from content.images import IMAGES_FOLDER, content_storage
from content.management.common import announce
from content.models import Dish, ReferencePhoto, Step


class Command(BaseCommand):
    help = (
        "List the content images that no dish, step or reference photo uses. With --delete, "
        "delete them. Only this database is asked: do not use --delete on a bucket that another "
        "environment uses too."
    )

    def add_arguments(self, parser):
        parser.add_argument("--delete", action="store_true", help="Delete them. No undo.")

    def handle(self, *args, delete, **options):
        announce(self, storage=True)
        storage = content_storage()
        # Files first: a photo uploaded in the meantime is then not in the list.
        files = list(list_files(storage, IMAGES_FOLDER))
        used = {
            name
            for model in (Dish, Step, ReferencePhoto)
            for name in model.objects.exclude(image="").values_list("image", flat=True)
        }
        unused = [name for name in files if name not in used]
        if delete and unused and used.isdisjoint(files):
            raise CommandError(
                "This database uses none of the images in the storage. "
                "It is probably the wrong database, so nothing was deleted."
            )
        for name in unused:
            if delete:
                storage.delete(name)
            self.stdout.write(name)
        if delete:
            self.stdout.write(self.style.SUCCESS(f"Deleted {len(unused)} unused images."))
        else:
            self.stdout.write(f"{len(unused)} of {len(files)} images are unused.")
            if unused:
                self.stdout.write("Run again with --delete to delete them.")


def list_files(storage, folder):
    try:
        folders, files = storage.listdir(folder)
    except FileNotFoundError:  # A local folder is made with its first file.
        return
    yield from (f"{folder}/{name}" for name in sorted(files) if name)
    for name in sorted(folders):
        yield from list_files(storage, f"{folder}/{name}")
