import json
from decimal import Decimal
from pathlib import Path

from django.conf import settings
from django.core.management.base import BaseCommand, CommandError
from django.db import transaction

from content.images import is_upload
from content.models import Continent, Country, Dish, Pack, StepIngredient

# In passport order. Antarctica is left out on purpose.
CONTINENTS = [
    ("south-america", "South America"),
    ("north-america", "North America"),
    ("europe", "Europe"),
    ("asia", "Asia"),
    ("africa", "Africa"),
    ("oceania", "Oceania"),
]


class Command(BaseCommand):
    help = (
        "Load continents, countries and recipes from the app's bundled content. Safe to run "
        "again: text is overwritten by the files; published flags are kept, and so are images "
        "and videos uploaded in the admin."
    )

    def add_arguments(self, parser):
        parser.add_argument("--path", type=Path, default=settings.CONTENT_DIR)

    @transaction.atomic
    def handle(self, *args, path, **options):
        if not (path / "countries.json").is_file():
            raise CommandError(f"No countries.json in {path}. Use --path.")

        for order, (continent_id, name) in enumerate(CONTINENTS, start=1):
            Continent.objects.update_or_create(
                pk=continent_id, defaults={"name": name, "order": order}
            )
        pack, _ = Pack.objects.get_or_create(pk="base", defaults={"name": "Base", "free": True})

        countries = read(path / "countries.json")["countries"]
        dish_count = 0
        for item in countries:
            values = {"name": item["name"], "continent_id": item["continent"]}
            country, _ = Country.objects.update_or_create(
                pk=item["code"],
                defaults=values,
                create_defaults={**values, "pack": pack, "published": True},
            )
            for order, recipe in enumerate(
                read(path / country.pk / "recipes.json")["dishes"], start=1
            ):
                guide = read(path / country.pk / "steps" / f"{recipe['id']}.json")
                import_dish(country, pack, order, recipe, guide)
                dish_count += 1

        self.stdout.write(
            self.style.SUCCESS(f"Imported {len(countries)} countries and {dish_count} dishes.")
        )


def read(file: Path):
    return json.loads(file.read_text(encoding="utf-8"))


def import_dish(country, pack, order, recipe, guide):
    values = {
        "country": country,
        "order": order,
        "name": recipe["name"],
        "difficulty": recipe["difficulty"],
        "minutes": recipe["timeMinutes"],
        "servings": recipe["servings"],
        "about": recipe["about"],
        "history": recipe["history"],
        "serve": guide["serve"],
        **media(recipe, "image"),
    }
    keep_uploads(Dish.objects.filter(pk=recipe["id"]).first(), values)
    dish, _ = Dish.objects.update_or_create(
        pk=recipe["id"],
        defaults=values,
        create_defaults={**values, "pack": pack, "published": True},
    )

    ingredients = {}
    for position, item in enumerate(recipe["ingredients"], start=1):
        amount = item.get("amount")
        ingredients[item["id"]], _ = dish.ingredients.update_or_create(
            key=item["id"],
            defaults={
                "order": position,
                "name": item["name"],
                "amount": None if amount is None else Decimal(str(amount)),
                "unit": item.get("unit") or "",
                "label": item.get("label") or "",
            },
        )
    dish.ingredients.exclude(key__in=ingredients).delete()

    sync_rows(dish.tools, [{"name": name} for name in guide["tools"]])
    steps = sync_rows(
        dish.steps,
        [
            {
                "text": step["text"],
                "tip": step.get("tip") or "",
                **media(step, "image", "video"),
            }
            for step in guide["steps"]
        ],
    )
    StepIngredient.objects.filter(step__dish=dish).delete()
    StepIngredient.objects.bulk_create(
        StepIngredient(step=row, ingredient=ingredients[key], order=position)
        for row, step in zip(steps, guide["steps"], strict=True)
        for position, key in enumerate(step["ingredients"], start=1)
    )


def media(item, *fields):
    """The URLs in the file. A null is left out, so that an upload in the admin is kept."""
    values = {field: item[field] for field in fields if item.get(field)}
    for field, url in values.items():
        if not url.startswith("https://"):
            raise CommandError(f"{field} must be a full https URL or null, not {url!r}.")
    return values


def keep_uploads(row, values):
    """An upload in the admin wins over a URL in the files."""
    for field in ("image", "video"):
        if field in values and is_upload(getattr(row, field, None)):
            del values[field]


def sync_rows(manager, items):
    """Match rows to items by position, so that images added in the admin stay on their row."""
    existing = list(manager.all())
    rows = []
    for index, item in enumerate(items):
        values = {**item, "order": index + 1}
        if index < len(existing):
            row = existing[index]
            keep_uploads(row, values)
            for field, value in values.items():
                setattr(row, field, value)
            row.save()
        else:
            row = manager.create(**values)
        rows.append(row)
    for surplus in existing[len(items) :]:
        surplus.delete()
    return rows
