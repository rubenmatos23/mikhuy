"""The recipe endpoints, on the app's real content files."""

import importlib
import json

import pytest
from django.apps import apps
from django.core.management import CommandError, call_command
from django.urls import reverse
from rest_framework.test import APIClient

from accounts.models import Player
from content.management.commands.import_content import media
from content.models import Country, Dish, Ingredient, StepIngredient
from tests.contract.golden import assert_matches_contract
from tests.factories import AttemptFactory, PlayerFactory, country_with_dishes

COUNTRY = "/api/v1/countries/ITA/dishes"
DISH = "/api/v1/dishes/ita-carbonara"
STEPS = "/api/v1/dishes/ita-carbonara/steps"
SCORES = {"ita-carbonara": 82, "ita-tiramisu": 76, "ita-risotto-milanese": 42}


@pytest.fixture
def italy(imported, player):
    for dish_id, score in SCORES.items():
        AttemptFactory(player=player, dish=Dish.objects.get(pk=dish_id), ai_score=score)


@pytest.mark.parametrize(
    ("url", "file"),
    [
        (COUNTRY, "country-dishes-ITA.json"),
        (DISH, "dish-ita-carbonara.json"),
        (STEPS, "dish-steps-ita-carbonara.json"),
    ],
)
def test_golden_files(api, italy, url, file):
    assert_matches_contract(api.get(url), file)


def test_all_dishes_equal_the_content_files(api, imported, settings):
    dish_count = 0
    for folder in filter(lambda path: path.is_dir(), settings.CONTENT_DIR.iterdir()):
        recipes = read(folder / "recipes.json")["dishes"]
        listed = api.get(f"/api/v1/countries/{folder.name}/dishes").json()["dishes"]
        assert [dish["id"] for dish in listed] == [recipe["id"] for recipe in recipes]
        for recipe in recipes:
            dish_count += 1
            detail = api.get(f"/api/v1/dishes/{recipe['id']}")
            steps = api.get(f"/api/v1/dishes/{recipe['id']}/steps")
            assert (detail.status_code, steps.status_code) == (200, 200)

            empty = {"amount": None, "unit": None, "label": None}
            recipe["ingredients"] = [{**empty, **item} for item in recipe["ingredients"]]
            progress = {"version": 1, "status": "not_cooked", "bestScore": None}
            assert detail.json() == {**recipe, **progress}

            guide = read(folder / "steps" / f"{recipe['id']}.json")
            guide["steps"] = [{"tip": None, **step} for step in guide["steps"]]
            assert steps.json() == {"version": 1, **guide}

            ids = {item["id"] for item in detail.json()["ingredients"]}
            for step in steps.json()["steps"]:
                assert set(step["ingredients"]) <= ids
    assert dish_count == 25


def read(file):
    return json.loads(file.read_text(encoding="utf-8"))


def test_amounts_are_short_json_numbers(api, imported):
    assert '"amount":400,' in api.get(DISH).content.decode()
    assert '"amount":1.2,' in api.get("/api/v1/dishes/ita-risotto-milanese").content.decode()


@pytest.mark.parametrize("stored", ["medium", "MEDIUM", "Medium"])
def test_difficulty_whatever_is_stored(api, imported, stored):
    Dish.objects.filter(pk="ita-carbonara").update(difficulty=stored)
    assert api.get(DISH).json()["difficulty"] == "Medium"
    assert api.get(COUNTRY).json()["dishes"][0]["difficulty"] == "Medium"


def test_players_see_their_own_progress(italy, api, client_for):
    other = PlayerFactory()
    AttemptFactory(player=other, dish=Dish.objects.get(pk="ita-lasagne"), ai_score=60)
    other_api, new_api = client_for(other), client_for(PlayerFactory())

    def seen(client):
        country = client.get(COUNTRY).json()
        dish = client.get(DISH).json()
        home = next(c for c in client.get("/api/v1/home").json()["countries"] if c["code"] == "ITA")
        assert {key: country[key] for key in home} == home
        passport = client.get("/api/v1/passport/countries/ITA").json()["dishes"]
        assert {d["id"]: (d["status"], d["bestScore"]) for d in country["dishes"]} == {
            d["dishId"]: (d["status"], d["bestScore"]) for d in passport
        }
        return country["state"], country["dishesCooked"], dish["status"], dish["bestScore"]

    assert seen(api) == ("in_progress", 2, "cooked", 82)
    assert seen(other_api) == ("in_progress", 1, "not_cooked", None)
    assert seen(new_api) == ("not_started", 0, "not_cooked", None)


@pytest.mark.parametrize("url", [COUNTRY, DISH, STEPS])
def test_401_without_a_valid_token(imported, url):
    client = APIClient()
    assert client.get(url).status_code == 401
    client.credentials(HTTP_AUTHORIZATION="Bearer wrong")
    assert client.get(url).status_code == 401


def test_404_unknown_or_unpublished(api, imported):
    def assert_not_found(url, code):
        response = api.get(url)
        assert response.status_code == 404
        assert response.json() == {"version": 1, "error": code}

    assert_not_found("/api/v1/countries/XXX/dishes", "country_not_found")
    assert_not_found("/api/v1/dishes/nope", "dish_not_found")
    assert_not_found("/api/v1/dishes/nope/steps", "dish_not_found")

    Dish.objects.filter(pk="ita-carbonara").update(published=False)
    Country.objects.filter(pk="PER").update(published=False)
    for dish_id in ["ita-carbonara", "per-ceviche"]:
        assert_not_found(f"/api/v1/dishes/{dish_id}", "dish_not_found")
        assert_not_found(f"/api/v1/dishes/{dish_id}/steps", "dish_not_found")
    for code in ["ITA", "PER"]:  # Italy has only 4 published dishes left.
        assert_not_found(f"/api/v1/countries/{code}/dishes", "country_not_found")


@pytest.mark.parametrize(
    ("url", "queries"),
    [
        (COUNTRY, 5),  # Player, cooked per country, country, results, dishes.
        (DISH, 4),  # Player, dish, ingredients, result.
        (STEPS, 6),  # Player, dish, tools, steps, step ingredients, ingredients.
    ],
)
def test_query_count(api, italy, django_assert_num_queries, url, queries):
    with django_assert_num_queries(queries):
        assert api.get(url).status_code == 200


def test_uploads_survive_the_import_and_are_full_urls(api, imported, make_photo):
    dish = Dish.objects.get(pk="ita-carbonara")
    dish.image = make_photo()
    dish.save()
    step = dish.steps.first()
    step.image, step.video = make_photo(), make_photo(name="step.mp4")
    step.save()

    call_command("import_content", verbosity=0)

    dish.refresh_from_db()
    step.refresh_from_db()
    assert dish.image and step.image and step.video
    host = "http://testserver"
    assert api.get(DISH).json()["image"] == host + dish.image.url
    assert api.get(COUNTRY).json()["dishes"][0]["image"] == host + dish.image.url
    first = api.get(STEPS).json()["steps"][0]
    assert (first["image"], first["video"]) == (host + step.image.url, host + step.video.url)


def test_urls_of_the_content_files_are_kept_as_they_are(api, imported):
    url = "https://cdn.example.com/carbonara%20one.jpg"
    assert media({"image": url, "video": None}, "image", "video") == {"image": url}
    Dish.objects.filter(pk="ita-carbonara").update(image=url)
    assert api.get(DISH).json()["image"] == url
    with pytest.raises(CommandError):
        media({"image": "carbonara.jpg"}, "image")


def test_admin_edits_the_ingredients_of_a_step(client, imported):
    client.force_login(Player.objects.create_superuser("staff", password="staff-password"))
    step = Dish.objects.get(pk="ita-carbonara").steps.get(order=2)
    row = step.step_ingredients.get()
    url = reverse("admin:content_step_change", args=[step.pk])
    formset = client.get(url).context["inline_admin_formsets"][0].formset
    choices = formset.forms[0].fields["ingredient"].queryset
    assert {ingredient.dish_id for ingredient in choices} == {"ita-carbonara"}

    pepper = Ingredient.objects.get(dish="ita-carbonara", key="black-pepper")
    prefix = formset.prefix
    data = {
        "order": 2,
        "text": step.text,
        f"{prefix}-TOTAL_FORMS": 2,
        f"{prefix}-INITIAL_FORMS": 1,
        f"{prefix}-0-id": row.pk,
        f"{prefix}-0-step": step.pk,
        f"{prefix}-0-ingredient": row.ingredient_id,
        f"{prefix}-0-order": 2,
        f"{prefix}-1-step": step.pk,
        f"{prefix}-1-ingredient": pepper.pk,
        f"{prefix}-1-order": 1,
    }
    assert client.post(url, data).status_code == 302
    keys = [row.ingredient.key for row in step.step_ingredients.all()]
    assert keys == ["black-pepper", "guanciale"]


def test_migration_numbers_existing_step_ingredients(db):
    dish = country_with_dishes().dishes.first()
    first, second = (
        Ingredient.objects.create(dish=dish, key=key, name=key, order=order)
        for key, order in [("a", 1), ("b", 2)]
    )
    for order in (1, 2):
        step = dish.steps.create(order=order, text="Cook.")
        for ingredient in (second, first):
            StepIngredient.objects.create(step=step, ingredient=ingredient)

    migration = importlib.import_module("content.migrations.0002_step_ingredient_order")
    migration.number_ingredients(apps, None)

    for step in dish.steps.all():
        rows = [(row.ingredient.key, row.order) for row in step.step_ingredients.all()]
        assert rows == [("a", 1), ("b", 2)]
