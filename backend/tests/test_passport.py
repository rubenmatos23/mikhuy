import pytest

from game.progress import country_progress
from tests.factories import AttemptFactory, DishFactory, country_with_dishes


def test_countries_with_progress_first_then_a_to_z(player):
    country_with_dishes(name="Zambia", cooked_by=player, cooked=1)
    country_with_dishes(name="Belgium", cooked_by=player, cooked=5)
    country_with_dishes(name="Austria")
    country_with_dishes(name="Åland")

    names = [country.name for country in country_progress(player)]
    assert names == ["Belgium", "Zambia", "Åland", "Austria"]


def test_a_country_needs_to_be_published_with_five_dishes(player, api):
    country_with_dishes(code="OKK")
    country_with_dishes(code="FOU", dishes=4)
    country_with_dishes(code="HID", published=False)

    assert [country.code for country in country_progress(player)] == ["OKK"]
    assert api.get("/api/v1/passport/countries/OKK").status_code == 200
    assert api.get("/api/v1/passport/countries/FOU").status_code == 404
    assert api.get("/api/v1/passport/countries/HID").status_code == 404


@pytest.mark.parametrize(
    ("scores", "status", "best"),
    [
        ([], "not_cooked", None),
        ([0], "tried", 0),
        ([49], "tried", 49),
        ([50], "cooked", 50),
        ([80, 30], "cooked", 80),
    ],
)
def test_dish_status(player, api, scores, status, best):
    country = country_with_dishes(code="AAA", dishes=4)
    dish = DishFactory(country=country, order=5)
    for score in scores:
        AttemptFactory(player=player, dish=dish, ai_score=score)

    dishes = api.get("/api/v1/passport/countries/AAA").json()["dishes"]
    row = next(item for item in dishes if item["dishId"] == dish.pk)
    assert (row["status"], row["bestScore"]) == (status, best)


def test_a_tried_dish_does_not_start_the_country(player):
    country = country_with_dishes()
    AttemptFactory(player=player, dish=country.dishes.first(), ai_score=49)
    assert country_progress(player)[0].state == "not_started"
