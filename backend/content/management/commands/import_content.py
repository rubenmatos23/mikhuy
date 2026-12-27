from difflib import SequenceMatcher
from pathlib import Path

from django.conf import settings
from django.core.management.base import BaseCommand, CommandError
from django.db import transaction

from content.images import is_upload
from content.management.common import add_selection, add_yes, announce, confirm
from content.models import Continent, Country, Dish, Pack, StepIngredient
from content.recipe_files import BASE_PACK, CONTINENTS, Reader


class Command(BaseCommand):
    help = (
        "Add the countries and recipes of a folder that the database does not have. Existing ones "
        "are only changed with --overwrite. Dishes and photos are never deleted, and photos "
        "uploaded in the admin are kept."
    )

    def add_arguments(self, parser):
        parser.add_argument(
            "--from",
            dest="folder",
            type=Path,
            default=settings.CONTENT_DIR,
            help="A folder of export_content. Without it: the files bundled with the app.",
        )
        add_selection(parser)
        parser.add_argument(
            "--overwrite",
            action="store_true",
            help="Also update existing countries and dishes from the files. Steps, ingredients "
            "and tools that are no longer in a file are removed.",
        )
        parser.add_argument("--dry-run", action="store_true", help="Only say what would happen.")
        add_yes(parser)

    def handle(self, *args, folder, country, dish, overwrite, dry_run, yes, **options):
        announce(self)
        reader = Reader(folder)
        countries = reader.read()
        if reader.errors:
            for error in reader.errors:
                self.stdout.write(self.style.ERROR(error))
            raise CommandError(f"{len(reader.errors)} errors in {folder}. Nothing was changed.")
        countries = select(countries, country, dish, folder)
        if not dry_run:
            confirm(yes)

        with transaction.atomic():
            importer = Importer(overwrite)
            for item in countries:
                # Of a single dish, the country is only added when it is missing.
                importer.save_country(item, only_add=dish is not None)
            transaction.set_rollback(dry_run)

        for line in importer.lines:
            self.stdout.write(line)
        if importer.kept:
            self.stdout.write(
                f"Countries and dishes already there, not changed: {importer.kept}. "
                "Use --overwrite to update them."
            )
        summary = f"{importer.added} added, {importer.changed} changed."
        self.stdout.write(
            f"Dry run, nothing was saved: {summary}" if dry_run else self.style.SUCCESS(summary)
        )


def select(countries, code, dish_id, folder):
    if code:
        countries = [country for country in countries if country.code == code]
        if not countries:
            raise CommandError(f"There is no country {code} in {folder}.")
    if dish_id:
        for country in countries:
            country.dishes = [dish for dish in country.dishes if dish.id == dish_id]
        countries = [country for country in countries if country.dishes]
        if not countries:
            place = f"{code} of {folder}" if code else folder
            raise CommandError(f"There is no dish {dish_id} in {place}.")
    return countries


class Importer:
    """Saves the files, only where something differs. Runs in the caller's transaction."""

    def __init__(self, overwrite):
        self.overwrite = overwrite
        self.lines = []
        self.added = self.changed = self.kept = 0
        for order, (pk, name) in enumerate(CONTINENTS, start=1):
            Continent.objects.get_or_create(pk=pk, defaults={"name": name, "order": order})
        Pack.objects.get_or_create(pk=BASE_PACK, defaults={"name": "Base", "free": True})

    def save_country(self, item, only_add):
        row = Country.objects.filter(pk=item.code).first()
        if row is None:
            new = {"pack_id": BASE_PACK, "published": True, **item.values}
            row = Country.objects.create(pk=item.code, **new)
            self.report(f"country {item.code}", new=True)
        elif self.overwrite and not only_add:
            self.report(f"country {item.code}", changes=update(row, item.values))
        elif not only_add:
            self.kept += 1
        for position, dish in enumerate(item.dishes, start=1):
            self.save_dish(row, position, dish)

    def save_dish(self, country, position, item):
        dish = Dish.objects.filter(pk=item.id).first()
        if dish is None:
            defaults = {"order": position, "pack_id": BASE_PACK, "published": True}
            dish = Dish.objects.create(pk=item.id, country=country, **{**defaults, **item.values})
            self.save_parts(dish, item)
            self.report(f"dish {item.id}", new=True)
        elif dish.country_id != country.pk:
            raise CommandError(
                f"{item.id} is a dish of {dish.country_id} in the database, not of {country.pk}. "
                "Nothing was changed."
            )
        elif self.overwrite:
            changes = update(dish, item.values) + self.save_parts(dish, item)
            self.report(f"dish {item.id}", changes=changes)
        else:
            self.kept += 1

    def report(self, what, new=False, changes=()):
        if new:
            self.added += 1
            self.lines.append(f"Add {what}")
        elif changes:
            self.changed += 1
            self.lines.append(f"Change {what}:")
            self.lines += [f"  {change}" for change in changes]

    def save_parts(self, dish, item):
        existing = list(dish.ingredients.all())
        by_key = {row.key: row for row in existing}
        rows, changes = sync(
            dish.ingredients,
            "ingredient",
            existing,
            [by_key.get(values["key"]) for values in item.ingredients],
            item.ingredients,
        )
        ingredients = {row.key: row for row in rows}

        existing = list(dish.tools.all())
        matches = match(existing, [row.name for row in existing], item.tools)
        values = [{"name": name} for name in item.tools]
        changes += sync(dish.tools, "tool", existing, matches, values)[1]

        existing = list(dish.steps.all())
        values = [step for step, _ in item.steps]
        texts = [step["text"] for step in values]
        matches = match(existing, [row.text for row in existing], texts)
        steps, step_changes = sync(dish.steps, "step", existing, matches, values)
        changes += step_changes
        for number, (step, (_, keys)) in enumerate(zip(steps, item.steps, strict=True), start=1):
            links = step.step_ingredients
            if [link.ingredient.key for link in links.select_related("ingredient")] == keys:
                continue
            links.all().delete()
            StepIngredient.objects.bulk_create(
                StepIngredient(step=step, ingredient=ingredients[key], order=order)
                for order, key in enumerate(keys, start=1)
            )
            changes.append(f"step {number}: ingredients")
        return changes


def update(row, values):
    """Set the values that differ, and return their names."""
    changed = []
    for name, value in values.items():
        current = getattr(row, name)
        if name in ("image", "video") and (not value or is_upload(current)):
            continue  # An upload wins over a link, and a missing link does not remove a photo.
        if current != value:
            setattr(row, name, value)
            changed.append(name)
    if changed:
        row.save(update_fields=changed)
    return [name.removesuffix("_id") for name in changed]


def sync(manager, what, existing, matches, items):
    """Make the rows of a dish equal to the items. matches[i] is the row of items[i], or None."""
    rows, changes = [], []
    for number, (row, values) in enumerate(zip(matches, items, strict=True), start=1):
        if row is None:
            row = manager.create(order=number, **values)
            changes.append(f"add {describe(what, number, row)}")
        elif names := update(row, values):
            changes.append(f"{describe(what, number, row)}: {', '.join(names)}")
        rows.append(row)
    removed = [row for row in existing if row not in rows]
    for row in removed:
        photo = " (its photo stays in the storage)" if getattr(row, "image", None) else ""
        changes.append(f"REMOVE {describe(what, existing.index(row) + 1, row)}{photo}")
        row.delete()

    # Numbers with gaps are left alone while they give the right order.
    places = [(row.order, row.pk) for row in rows]
    if removed or None in matches or places != sorted(places):
        moved = False
        for number, row in enumerate(rows, start=1):
            if row.order != number:
                row.order, moved = number, True
                row.save(update_fields=["order"])
        if places != sorted(places) and moved:
            changes.append(f"order of the {what}s")
    return rows, changes


def describe(what, number, row):
    text = getattr(row, "text", None) or f"{getattr(row, 'key', None) or row.name}"
    text = text if len(text) <= 60 else f"{text[:57]}..."
    return f"{what} {number} ({text})" if what == "step" else f"{what} {text}"


def match(rows, old_texts, texts):
    """The row of each text, or None: the same text, else a similar one, else the same place.

    So a step keeps its photo when it is edited or moved, or when another one is removed.
    """
    found = [None] * len(texts)
    free = list(range(len(rows)))
    for alike in (1.0, 0.5):
        for index, text in enumerate(texts):
            if found[index] is not None or not free:
                continue
            best = max(free, key=lambda i: (similarity(old_texts[i], text), -abs(i - index)))
            if similarity(old_texts[best], text) >= alike:
                found[index] = best
                free.remove(best)
    for index in range(len(texts)):
        if found[index] is None and index in free:  # Rewritten completely.
            found[index] = index
    return [None if index is None else rows[index] for index in found]


def similarity(a, b):
    return 1.0 if a == b else min(SequenceMatcher(None, a, b, autojunk=False).ratio(), 0.99)
