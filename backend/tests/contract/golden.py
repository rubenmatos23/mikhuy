"""Compare responses with the golden files in docs/api (docs/architecture.md 3.2)."""

import json
from pathlib import Path

GOLDEN_DIR = Path(__file__).resolve().parents[3] / "docs" / "api"


def golden(name):
    return json.loads((GOLDEN_DIR / name).read_text(encoding="utf-8"))


def assert_matches_contract(response, name, exact=True):
    assert response.status_code == 200, response.content
    actual, expected = response.json(), golden(name)
    assert_same_shape(actual, expected)
    if exact:
        assert actual == expected


def assert_same_shape(actual, expected, path="$"):
    """Same keys at every level, same JSON types, null exactly where the example has null.

    Lists may be longer than in the example; extra items must look like its last item.
    """
    assert type(actual) is type(expected), f"{path}: {actual!r} is not like {expected!r}"
    if isinstance(expected, dict):
        assert set(actual) == set(expected), path
        for key in expected:
            assert_same_shape(actual[key], expected[key], f"{path}.{key}")
    elif isinstance(expected, list) and expected:
        assert len(actual) >= len(expected), path
        for index, item in enumerate(actual):
            example = expected[min(index, len(expected) - 1)]
            assert_same_shape(item, example, f"{path}[{index}]")
