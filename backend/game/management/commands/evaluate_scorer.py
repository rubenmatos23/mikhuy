import csv
from datetime import datetime
from pathlib import Path

from django.conf import settings
from django.core.exceptions import ValidationError
from django.core.management.base import BaseCommand, CommandError

from content.management.common import announce
from content.models import Dish
from game.photos import ai_jpeg
from game.scoring import ClaudeScorer, ScoringUnavailable

VERDICTS = ["ok", "not_food", "wrong_dish", "not_a_real_dish"]
COLUMNS = ["file", "dish_id", "expected_verdict", "my_score"]
RESULT_COLUMNS = [
    "file",
    "dish_id",
    "model",
    "run",
    "expected_verdict",
    "verdict",
    "my_score",
    "score",
    "difference",
    "input_tokens",
    "output_tokens",
    "seconds",
    "error",
]


class Command(BaseCommand):
    help = (
        "Score a folder of photos with one or more AI models and compare with your own scores. "
        "The folder has the photos and photos.csv, with the columns file, dish_id, "
        "expected_verdict and my_score (may be empty). Every call is paid. Saves no attempts."
    )

    def add_arguments(self, parser):
        parser.add_argument("folder", type=Path)
        parser.add_argument("--models", default=settings.SCORING_MODEL, help="Comma-separated.")
        parser.add_argument("--repeat", type=int, default=1, help="Times to score each photo.")
        parser.add_argument("--csv", type=Path, help="Default: photos.csv in the folder.")
        parser.add_argument("--out", type=Path, help="Default: results-<time>.csv in the folder.")

    def handle(self, folder, models, repeat, csv, out, **options):
        models = [model.strip() for model in models.split(",") if model.strip()]
        out = out or folder / f"results-{datetime.now():%Y%m%d-%H%M%S}.csv"
        if not settings.ANTHROPIC_API_KEY:
            raise CommandError("ANTHROPIC_API_KEY is not set.")
        if not models or repeat < 1:
            raise CommandError("Give at least one model, and a --repeat of 1 or more.")
        if out.exists():
            raise CommandError(f"{out} already exists.")
        announce(self)
        rows = read_rows(folder, csv or folder / "photos.csv")

        calls = len(rows) * len(models) * repeat
        self.stdout.write(
            f"{len(rows)} photos x {len(models)} models x {repeat} runs = {calls} paid AI calls "
            "(a failed call may be tried once more)."
        )
        self.confirm()
        self.evaluate(rows, models, repeat, out, calls)
        self.stdout.write(self.style.SUCCESS(f"Results: {out}"))

    def confirm(self):
        try:
            answer = input('Type "yes" to continue: ')
        except EOFError:
            raise CommandError("Nobody to ask. Nothing was sent.") from None
        if answer.strip().lower() != "yes":
            raise CommandError("Cancelled. Nothing was sent.")

    def evaluate(self, rows, models, repeat, out, calls):
        done = 0
        with out.open("x", newline="", encoding="utf-8") as file:
            writer = csv.DictWriter(file, RESULT_COLUMNS)
            writer.writeheader()
            for row in rows:
                for model in models:
                    for run in range(1, repeat + 1):
                        result = assess(row, model)
                        writer.writerow({**row["given"], "model": model, "run": run, **result})
                        file.flush()  # Paid for: keep it if a later call goes wrong.
                        done += 1
                        self.stdout.write(
                            f"{done}/{calls} {row['given']['file']} {model}: "
                            f"{result['verdict']} {result.get('score', '')}"
                        )


def read_rows(folder, path) -> list[dict]:
    """Check everything first, so that no call is paid for a list with a mistake."""
    if not path.is_file():
        raise CommandError(f"There is no file {path}.")
    with path.open(newline="", encoding="utf-8-sig") as file:
        reader = csv.DictReader(file)
        if missing := [name for name in COLUMNS if name not in (reader.fieldnames or [])]:
            raise CommandError(
                f"{path.name} needs comma-separated columns. Missing: {', '.join(missing)}."
            )
        lines = [{name: (line[name] or "").strip() for name in COLUMNS} for line in reader]
    if not lines:
        raise CommandError(f"{path.name} has no photos.")

    dishes = Dish.objects.select_related("country").in_bulk({line["dish_id"] for line in lines})
    rows, problems = [], []
    for line in lines:
        photo, score, problem = folder / line["file"], line["my_score"], None
        content = b""
        if line["dish_id"] not in dishes:
            problem = f"there is no dish {line['dish_id']!r}"
        elif line["expected_verdict"] not in VERDICTS:
            problem = f"expected_verdict must be one of {', '.join(VERDICTS)}"
        elif score and not (score.isdecimal() and int(score) <= 100):
            problem = "my_score must be empty or 0-100"
        elif not photo.is_file():
            problem = "the file does not exist"
        else:
            content = photo.read_bytes()
            try:
                ai_jpeg(content)
            except ValidationError as error:
                problem = error.messages[0]
        if problem:
            problems.append(f"{line['file']}: {problem}")
        else:
            rows.append({"given": line, "photo": content, "dish": dishes[line["dish_id"]]})
    if problems:
        raise CommandError("\n".join(["Nothing was sent.", *problems]))
    return rows


def assess(row, model) -> dict:
    dish = row["dish"]
    try:
        assessment = ClaudeScorer(model).assess(
            row["photo"], dish, list(dish.reference_photos.order_by("pk"))
        )
    except ScoringUnavailable as error:
        return {"verdict": "error", "error": str(error)}
    result = {
        "verdict": assessment.answer.verdict,
        "input_tokens": assessment.input_tokens,
        "output_tokens": assessment.output_tokens,
        "seconds": f"{assessment.seconds:.1f}",
    }
    if result["verdict"] == "ok":
        result["score"] = assessment.score
        if my_score := row["given"]["my_score"]:
            result["difference"] = assessment.score - int(my_score)
    return result
