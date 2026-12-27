import re

import pytest
from django.core.management import call_command
from django.urls import reverse
from rest_framework.authtoken.models import Token

from accounts.models import Player
from content.models import Country, Dish, Ingredient, Step, StepIngredient, Tool
from game.models import ManualReview


@pytest.fixture
def staff_client(client, db):
    client.force_login(Player.objects.create_superuser("staff", password="staff-password"))
    return client


def test_overwriting_import_is_idempotent_and_keeps_unpublished(imported):
    def counts():
        models = (Country, Dish, Ingredient, Tool, Step, StepIngredient)
        return [model.objects.count() for model in models]

    before = counts()
    assert before[:5] == [5, 25, 187, 94, 146]
    Dish.objects.filter(pk="ita-lasagne").update(published=False, name="Changed")

    call_command("import_content", overwrite=True, verbosity=0)
    assert counts() == before
    lasagne = Dish.objects.get(pk="ita-lasagne")
    assert (lasagne.published, lasagne.name) == (False, "Lasagne alla bolognese")


def test_seed_demo_twice(db, settings, client_for, capsys):
    settings.DEBUG = True
    call_command("seed_demo")
    call_command("seed_demo")

    player = Player.objects.get(username="demo")
    token = re.findall(r"Token (\w+)", capsys.readouterr().out)[-1]
    assert Token.objects.get(key=token).user == player
    api = client_for(player)
    countries = api.get("/api/v1/home").json()["countries"]
    assert {c["code"]: (c["state"], c["dishesCooked"]) for c in countries} == {
        "PER": ("conquered", 5),
        "MEX": ("in_progress", 3),
        "ITA": ("in_progress", 2),
        "CZE": ("in_progress", 4),
        "JPN": ("in_progress", 1),
        "FRA": ("not_started", 0),
    }
    stats = api.get("/api/v1/settings").json()["stats"]
    assert (stats["averageScore"], stats["bestScore"], stats["streakWeeks"]) == (80, 91, 3)
    assert ManualReview.objects.get(status="pending").attempt.dish_id == "per-ceviche"


def test_admin_pages_open(staff_client, imported):
    for name, args in [
        ("content_country_changelist", []),
        ("content_country_change", ["ITA"]),
        ("content_country_add", []),
        ("content_dish_changelist", []),
        ("content_dish_change", ["ita-lasagne"]),
        ("content_dish_add", []),
        ("content_step_changelist", []),
        ("content_step_change", [Step.objects.first().pk]),
        ("content_step_add", []),
        ("accounts_player_changelist", []),
        ("accounts_player_change", [Player.objects.get().pk]),
        ("accounts_player_add", []),
    ]:
        assert staff_client.get(reverse(f"admin:{name}", args=args)).status_code == 200, name


@pytest.mark.parametrize(
    ("page_name", "pk", "field"),
    [("country", "ITA", "dishes-0-name"), ("dish", "ita-carbonara", "steps-0-text")],
)
def test_admin_saves_inlines(staff_client, imported, page_name, pk, field):
    url = reverse(f"admin:content_{page_name}_change", args=[pk])
    page = staff_client.get(url)
    forms = [page.context["adminform"].form]
    for inline in page.context["inline_admin_formsets"]:
        forms += [inline.formset.management_form, *inline.formset.forms]
    data = {}
    for form in forms:
        for bound in form:
            value = bound.value()
            if value or value == 0 and value is not False:
                data[bound.html_name] = value
    data[field] = "Renamed"
    before = [Dish.objects.count(), Ingredient.objects.count(), Step.objects.count()]

    response = staff_client.post(url, data)

    assert response.status_code == 302, response.context["errors"]
    assert [Dish.objects.count(), Ingredient.objects.count(), Step.objects.count()] == before
    assert Dish.objects.filter(name="Renamed").exists() or Step.objects.filter(text="Renamed")
