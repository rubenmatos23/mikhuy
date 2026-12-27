"""AI scoring behind one interface. Only the fake scorer exists (docs/architecture.md 2.7)."""

import hashlib
from dataclasses import dataclass
from typing import Protocol

from django.conf import settings
from django.core.exceptions import ImproperlyConfigured

from content.models import Dish, ReferencePhoto


@dataclass(frozen=True)
class ScoreResult:
    score: int
    resemblance: int
    presentation: int
    doneness: int
    compliment: str
    tip: str
    model: str


class Scorer(Protocol):
    def score(self, photo: bytes, dish: Dish, references: list[ReferencePhoto]) -> ScoreResult: ...


class FakeScorer:
    """Scores 20-99 from a hash: the same photo of the same dish always scores the same."""

    def __init__(self, result: ScoreResult | None = None):
        self.result = result

    def score(self, photo: bytes, dish: Dish, references: list[ReferencePhoto]) -> ScoreResult:
        if self.result:
            return self.result
        digest = hashlib.sha256(dish.pk.encode() + photo).digest()
        base = 25 + digest[0] % 70
        parts = [base + byte % 11 - 5 for byte in digest[1:4]]
        return ScoreResult(
            score=round(sum(parts) / 3),
            resemblance=parts[0],
            presentation=parts[1],
            doneness=parts[2],
            compliment=f"Your {dish.name} looks made with care.",
            tip="Take the photo in daylight and show the whole plate.",
            model="fake",
        )


class SimulatedScorer:
    """Gives the score that a tester chose. The photo is not looked at and may be empty."""

    MODEL = "simulated"

    def __init__(self, chosen_score: int):
        self.chosen_score = chosen_score

    def score(self, photo: bytes, dish: Dish, references: list[ReferencePhoto]) -> ScoreResult:
        return ScoreResult(
            score=self.chosen_score,
            resemblance=self.chosen_score,
            presentation=self.chosen_score,
            doneness=self.chosen_score,
            compliment="This is a simulated compliment.",
            tip="This is a simulated tip.",
            model=self.MODEL,
        )


SCORERS = {"fake": FakeScorer}


def get_scorer() -> Scorer:
    try:
        return SCORERS[settings.SCORER]()
    except KeyError:
        raise ImproperlyConfigured(f"Unknown SCORER: {settings.SCORER!r}") from None
