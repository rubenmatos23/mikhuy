"""The content files: countries.json, <CODE>/recipes.json and <CODE>/steps/<dishId>.json.

The format is that of the files bundled with the app. A database field that those files do not
have is an extra: an optional key, found from the models, so that new fields need no code here.
"""

import json
import re
from dataclasses import dataclass, field
from decimal import Decimal

from django.core.exceptions import ValidationError
from django.core.serializers.json import DjangoJSONEncoder
from django.db import models

from content.images import is_upload
from content.models import Continent, Country, Dish, Ingredient, Pack, Step

# JSON key -> model field, of the keys that the bundled files have.
KEYS = {
    Country: {"code": "code", "name": "name", "continent": "continent"},
    Dish: {
        "id": "id",
        "name": "name",
        "difficulty": "difficulty",
        "timeMinutes": "minutes",
        "servings": "servings",
        "image": "image",
        "about": "about",
        "history": "history",
    },
    Ingredient: {"id": "key", "name": "name", "amount": "amount", "unit": "unit", "label": "label"},
    Step: {"text": "text", "tip": "tip", "image": "image", "video": "video"},
}
# These may be missing or null, which means empty.
OPTIONAL = {"image", "video", "tip", "amount", "unit", "label"}
# Written elsewhere: "serve" is in the steps file, the rest follows from the place in the files.
ELSEWHERE = {
    Country: set(),
    Dish: {"country", "serve"},
    Ingredient: {"dish", "order"},
    Step: {"dish", "order"},
}
BASE_PACK = "base"  # Made by the import.
CONTINENTS = [  # In passport order. Antarctica is left out on purpose.
    ("south-america", "South America"),
    ("north-america", "North America"),
    ("europe", "Europe"),
    ("asia", "Asia"),
    ("africa", "Africa"),
    ("oceania", "Oceania"),
]


def extras(model) -> dict:
    """JSON key -> model field, of the fields that the bundled files do not have."""
    known = {*KEYS[model].values(), *ELSEWHERE[model]}
    return {
        re.sub(r"_(\w)", lambda match: match[1].upper(), item.name): item.name
        for item in model._meta.concrete_fields
        if item.name not in known and not item.auto_created
    }


# Writing


def write_files(countries, dishes) -> dict[str, str]:
    """File name -> text."""
    rows = [_row(country) for country in countries]
    lines = ",\n".join(f"    {{ {json_text(row, indent=None)[1:-1]} }}" for row in rows)
    files = {"countries.json": f'{{\n  "countries": [\n{lines}\n  ]\n}}\n'}
    for country in countries:
        members = [dish for dish in dishes if dish.country_id == country.pk]
        recipes = {
            "code": country.pk,
            "name": country.name,
            "dishes": [
                {**_row(dish), "ingredients": [_row(item) for item in dish.ingredients.all()]}
                for dish in members
            ],
        }
        files[f"{country.pk}/recipes.json"] = json_text(recipes) + "\n"
        for dish in members:
            files[f"{country.pk}/steps/{dish.pk}.json"] = json_text(_guide(dish)) + "\n"
    return files


def json_text(value, indent=2):
    return json.dumps(value, indent=indent, ensure_ascii=False, cls=DjangoJSONEncoder)


def _row(row):
    model = type(row)
    values = {}
    for key, name in {**KEYS[model], **extras(model)}.items():
        value = getattr(row, model._meta.get_field(name).attname)
        if key in ("image", "video"):
            # An upload travels as a file (export_images). Its URL belongs to this environment.
            value = value.name if value and not is_upload(value) else None
        elif key in OPTIONAL and value in (None, ""):
            continue
        elif key == "amount":
            value = int(value) if value == int(value) else float(value)
        elif key == "difficulty":
            value = value.capitalize()
        values[key] = value
    return values


def _guide(dish):
    steps = []
    for step in dish.steps.all():
        row = _row(step)
        keys = [item.ingredient.key for item in step.step_ingredients.all()]
        steps.append({"text": row.pop("text"), "ingredients": keys, **row})
    return {
        "dishId": dish.pk,
        "tools": [tool.name for tool in dish.tools.all()],
        "serve": dish.serve,
        "steps": steps,
    }


# Reading


@dataclass
class DishFile:
    """Values are by model attribute, ready to be set. Extras not in the file are absent."""

    id: str
    values: dict
    ingredients: list[dict] = field(default_factory=list)
    tools: list[str] = field(default_factory=list)
    steps: list[tuple[dict, list[str]]] = field(default_factory=list)  # Values, ingredient keys.


@dataclass
class CountryFile:
    code: str
    values: dict
    dishes: list[DishFile] = field(default_factory=list)


class Reader:
    """Reads and checks a whole folder. `errors` has everything that is wrong with it."""

    def __init__(self, folder):
        self.folder = folder
        self.errors = []

    def read(self) -> list[CountryFile]:
        name = "countries.json"
        content = self._file(name, {"countries"})
        countries, dish_ids = [], []
        for position, item in enumerate(self._list(name, content, "countries", dict), start=1):
            values = self._values(f"{name}, country {position}", item, Country)
            code = values.pop("code", None)
            if not code:
                continue
            if not re.fullmatch(r"\w{1,3}", code):
                self._error(name, f"{code!r} is not a country code")
                continue
            country = CountryFile(code, values)
            self._read_dishes(country)
            countries.append(country)
            dish_ids += [dish.id for dish in country.dishes]
        self._unique(name, "country", [country.code for country in countries])
        self._unique(self.folder.name, "dish", dish_ids)
        return countries

    def _read_dishes(self, country):
        name = f"{country.code}/recipes.json"
        content = self._file(name, {"code", "name", "dishes"})
        if content and content.get("code") != country.code:
            self._error(name, f'"code" must be {country.code!r}')
        for position, item in enumerate(self._list(name, content, "dishes", dict), start=1):
            where = f"{name}, dish {position}"
            values = self._values(where, item, Dish, {"ingredients"})
            dish_id = values.pop("id", None)
            if not dish_id:
                continue
            dish = DishFile(dish_id, values)
            for number, row in enumerate(self._list(where, item, "ingredients", dict), start=1):
                place = f"{name}, {dish_id}, ingredient {number}"
                dish.ingredients.append(self._values(place, row, Ingredient))
            keys = [row.get("key") for row in dish.ingredients]
            self._unique(f"{name}, {dish_id}", "ingredient", keys)
            self._read_steps(country, dish, keys)
            country.dishes.append(dish)

    def _read_steps(self, country, dish, ingredient_keys):
        name = f"{country.code}/steps/{dish.id}.json"
        content = self._file(name, {"dishId", "tools", "serve", "steps"})
        if content is None:
            return
        if content.get("dishId") != dish.id:
            self._error(name, f'"dishId" must be {dish.id!r}')
        if "serve" in content:
            dish.values["serve"] = self._value(f"{name}, serve", Dish, "serve", content["serve"])
        else:
            self._error(name, '"serve" is missing')
        dish.tools = self._list(name, content, "tools", str)
        if not all(0 < len(tool) <= 200 for tool in dish.tools):
            self._error(name, "a tool must have 1 to 200 characters")
        for number, item in enumerate(self._list(name, content, "steps", dict), start=1):
            where = f"{name}, step {number}"
            values = self._values(where, item, Step, {"ingredients"})
            keys = self._list(where, item, "ingredients", str)
            self._unique(where, "ingredient", keys)
            for key in keys:
                if key not in ingredient_keys:
                    self._error(where, f"{key!r} is not an ingredient of the dish")
            dish.steps.append((values, keys))

    def _file(self, name, keys):
        try:
            # utf-8-sig: some Windows editors put a mark at the start of the file.
            content = json.loads((self.folder / name).read_text(encoding="utf-8-sig"))
        except FileNotFoundError:
            self._error(name, "the file is missing")
        except (OSError, ValueError) as error:  # Not JSON, or not UTF-8.
            self._error(name, f"cannot be read: {error}")
        else:
            if isinstance(content, dict):
                self._unknown(name, content.keys() - keys)
                return content
            self._error(name, "must be a JSON object")
        return None

    def _list(self, where, content, key, kind):
        if content is None:
            return []
        items = content.get(key)
        if isinstance(items, list) and all(isinstance(item, kind) for item in items):
            return items
        self._error(where, f'"{key}" must be a list of {"texts" if kind is str else "objects"}')
        return []

    def _values(self, where, item, model, others=frozenset()):
        required, optional = KEYS[model], extras(model)
        self._unknown(where, item.keys() - required.keys() - optional.keys() - others)
        values = {}
        for key, name in {**required, **optional}.items():
            if key in item or key in OPTIONAL:
                attribute = model._meta.get_field(name).attname
                values[attribute] = self._value(f"{where}, {key}", model, name, item.get(key))
            elif key in required:
                self._error(where, f'"{key}" is missing')
        return values

    def _value(self, where, model, name, raw):
        column = model._meta.get_field(name)
        if raw is None and (column.null or name in ("image", "video", "tip", "unit", "label")):
            return None if column.null else ""
        if isinstance(column, models.ForeignKey):
            if not self._exists(column.related_model, raw):
                self._error(where, f"there is no {column.name} {raw!r}")
            return raw
        if not isinstance(raw, _json_types(column)) or (
            isinstance(raw, bool) and not isinstance(column, models.BooleanField)
        ):
            self._error(where, f"{raw!r} has the wrong type")
            return None
        if isinstance(column, models.FileField):
            if not raw.startswith("https://") or len(raw) > column.max_length:
                self._error(where, f"must be a full https URL or null, not {raw!r}")
            return raw
        try:
            return column.clean(Decimal(str(raw)) if isinstance(raw, float) else raw, None)
        except ValidationError as error:
            self._error(where, " ".join(error.messages))
            return None

    def _exists(self, model, pk):
        if model is Continent and pk in dict(CONTINENTS) or model is Pack and pk == BASE_PACK:
            return True
        return isinstance(pk, str | int) and model._default_manager.filter(pk=pk).exists()

    def _unique(self, where, what, ids):
        for item in sorted({item for item in ids if item and ids.count(item) > 1}):
            self._error(where, f"{what} {item!r} is there twice")

    def _unknown(self, where, keys):
        for key in sorted(keys):
            self._error(where, f"unknown key {key!r}")

    def _error(self, where, message):
        self.errors.append(f"{where}: {message}")


def _json_types(column):
    if isinstance(column, models.JSONField):
        return type(column.get_default())
    if isinstance(column, models.BooleanField):
        return bool
    if isinstance(column, models.IntegerField):
        return int
    if isinstance(column, models.DecimalField | models.FloatField):
        return (int, float)
    return str
