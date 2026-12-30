"""AI scoring behind one interface (docs/architecture.md 2.7). Nothing here touches game state."""

import base64
import hashlib
import logging
import time
from dataclasses import dataclass
from functools import cache
from typing import Literal, Protocol

import anthropic
import requests
from django.conf import settings
from django.core.exceptions import ImproperlyConfigured
from pydantic import BaseModel

from content.images import is_upload
from content.models import Dish, ReferencePhoto
from game.photos import ai_jpeg
from game.scoring_instructions import INSTRUCTIONS, INSTRUCTIONS_VERSION, dish_text

logger = logging.getLogger(__name__)


class RetakeNeeded(Exception):
    """The photo cannot be scored; the player should take another one."""

    def __init__(self, reason: str):
        super().__init__(reason)
        self.reason = reason


class ScoringUnavailable(Exception):
    """The AI gave no usable answer. The message says why, for the logs."""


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
    """`score` may also raise `RetakeNeeded` or `ScoringUnavailable`."""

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


class AIAnswer(BaseModel):
    """The JSON that the AI must answer with. The API does not enforce ranges: see `_is_valid`."""

    verdict: Literal["ok", "not_food", "wrong_dish", "not_a_real_dish"]
    resemblance: int
    presentation: int
    doneness: int
    compliment: str
    tip: str


@dataclass(frozen=True)
class Assessment:
    answer: AIAnswer
    model: str
    input_tokens: int
    output_tokens: int
    seconds: float

    @property
    def score(self) -> int:
        answer = self.answer
        return round((answer.resemblance + answer.presentation + answer.doneness) / 3)


class ClaudeScorer:
    MAX_REFERENCES = 2
    MAX_TOKENS = 4000

    def __init__(self, model: str | None = None):
        self.model = model or settings.SCORING_MODEL

    def score(self, photo: bytes, dish: Dish, references: list[ReferencePhoto]) -> ScoreResult:
        assessment = self.assess(photo, dish, references)
        answer = assessment.answer
        if answer.verdict != "ok":
            raise RetakeNeeded(answer.verdict)
        return ScoreResult(
            score=assessment.score,
            resemblance=answer.resemblance,
            presentation=answer.presentation,
            doneness=answer.doneness,
            compliment=answer.compliment.strip(),
            tip=answer.tip.strip(),
            model=assessment.model,
        )

    def assess(self, photo: bytes, dish: Dish, references: list[ReferencePhoto]) -> Assessment:
        """One AI call, with whatever verdict it gives. Raises `ScoringUnavailable`."""
        content = []
        for label, image in self._example_photos(dish, references):
            content += _labelled(label, image)
        content += _labelled("The player's photo, the one to score:", ai_jpeg(photo))
        content.append({"type": "text", "text": dish_text(dish)})

        started = time.monotonic()
        try:
            response = anthropic_client().messages.parse(
                model=self.model,
                max_tokens=self.MAX_TOKENS,
                system=INSTRUCTIONS,
                messages=[{"role": "user", "content": content}],
                output_format=AIAnswer,
                output_config={"effort": "low"},
            )
        except anthropic.APIError as error:
            # Not the error's text: only what is sure to hold no key or image data.
            details = [
                f"{name}={value}"
                for name in ("status_code", "type", "request_id")
                if (value := getattr(error, name, None))
            ]
            problem = " ".join([type(error).__name__, *details])
            self._log(problem, time.monotonic() - started)
            raise ScoringUnavailable(problem) from error
        except ValueError as error:  # Not JSON, or not the JSON we asked for.
            self._log("invalid output", time.monotonic() - started)
            raise ScoringUnavailable("invalid output") from error

        seconds = time.monotonic() - started
        answer, usage = response.parsed_output, response.usage
        problem = None
        if response.stop_reason != "end_turn":
            problem = f"stop_reason {response.stop_reason}"
        elif answer is None or not _is_valid(answer):
            problem = "invalid output"
        self._log(problem or answer.verdict, seconds, response.model, usage)
        if problem:
            raise ScoringUnavailable(problem)
        return Assessment(
            answer=answer,
            model=response.model,
            input_tokens=usage.input_tokens,
            output_tokens=usage.output_tokens,
            seconds=seconds,
        )

    def _example_photos(self, dish, references) -> list[tuple[str, bytes]]:
        photos = [_recipe_photo(reference.image) for reference in references[: self.MAX_REFERENCES]]
        photos = [photo for photo in photos if photo]
        if not photos and dish.image and (photo := _recipe_photo(dish.image)):
            photos = [photo]
        return [
            (f"Reference photo {number}, how the dish can look:", photo)
            for number, photo in enumerate(photos, start=1)
        ]

    def _log(self, verdict, seconds, model=None, usage=None):
        logger.info(
            "AI scoring: model=%s instructions=%s input_tokens=%s output_tokens=%s "
            "duration=%.1fs verdict=%s",
            model or self.model,
            INSTRUCTIONS_VERSION,
            usage.input_tokens if usage else "?",
            usage.output_tokens if usage else "?",
            seconds,
            verdict,
        )


def _is_valid(answer: AIAnswer) -> bool:
    if answer.verdict != "ok":
        return True  # The rest is not used.
    marks = (answer.resemblance, answer.presentation, answer.doneness)
    return all(0 <= mark <= 100 for mark in marks) and bool(
        answer.compliment.strip() and answer.tip.strip()
    )


def _labelled(label: str, jpeg: bytes) -> list[dict]:
    data = base64.standard_b64encode(jpeg).decode()
    source = {"type": "base64", "media_type": "image/jpeg", "data": data}
    return [{"type": "text", "text": label}, {"type": "image", "source": source}]


def _recipe_photo(image) -> bytes | None:
    """None when it cannot be read: the photo is then scored without it."""
    try:
        if is_upload(image):
            with image.storage.open(image.name) as file:
                data = file.read()
        else:  # A URL that came from the content files.
            response = requests.get(image.name, timeout=5)
            response.raise_for_status()
            data = response.content
        return ai_jpeg(data)
    except Exception as error:  # Each storage has its own errors.
        logger.warning("Recipe photo %s cannot be read: %s", image.name, type(error).__name__)
        return None


MAX_RETRY_WAIT = 5  # Seconds.


def _refuse_long_waits(response):
    """The SDK waits as long as the API asks before its retry, while the player is waiting too."""
    try:
        wait = float(response.headers.get("retry-after", 0))
    except ValueError:  # A date.
        wait = MAX_RETRY_WAIT + 1
    if wait > MAX_RETRY_WAIT:
        response.headers["x-should-retry"] = "false"


@cache
def anthropic_client() -> anthropic.Anthropic:
    """One per process, so that connections are reused."""
    return anthropic.Anthropic(
        api_key=settings.ANTHROPIC_API_KEY,
        timeout=25,
        max_retries=1,
        http_client=anthropic.DefaultHttpxClient(event_hooks={"response": [_refuse_long_waits]}),
    )


SCORERS = {"fake": FakeScorer, "claude": ClaudeScorer}


def get_scorer() -> Scorer:
    try:
        return SCORERS[settings.SCORER]()
    except KeyError:
        raise ImproperlyConfigured(f"Unknown SCORER: {settings.SCORER!r}") from None
