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
        (examples.ATTEMPT_RESULT, "attempt-result.json"),
        (examples.AUTH_SESSION, "auth-session.json"),
    ],
)
def test_docs_examples_are_the_golden_files(example, file):
    assert example == golden(file)
