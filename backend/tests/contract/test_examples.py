import pytest

from api import examples
from tests.contract.golden import golden


@pytest.mark.parametrize(
    ("example", "file"),
    [
        (examples.HOME, "home.json"),
        (examples.SETTINGS, "settings.json"),
        (examples.PASSPORT, "passport.json"),
        (examples.PASSPORT_COUNTRY, "passport-country-ITA.json"),
        (examples.COUNTRY_DISHES, "country-dishes-ITA.json"),
        (examples.DISH, "dish-ita-carbonara.json"),
        (examples.DISH_STEPS, "dish-steps-ita-carbonara.json"),
        (examples.ATTEMPT_RESULT, "attempt-result.json"),
        (examples.AUTH_SESSION, "auth-session.json"),
    ],
)
def test_docs_examples_are_the_golden_files(example, file):
    assert example == golden(file)
