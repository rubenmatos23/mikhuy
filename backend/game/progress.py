"""Read side of the game rules: what a player has cooked, per country."""

import unicodedata
from dataclasses import dataclass
from math import floor

from django.conf import settings
from django.db.models import Avg, Count, Max, Q

from content.models import Country
from game.models import DishProgress, Streak


@dataclass(frozen=True)
class CountryProgress:
    code: str
    name: str
    continent_id: str
    dishes_cooked: int
    dishes_total: int

    @property
    def state(self) -> str:
        if self.dishes_cooked == 0:
            return "not_started"
        return "conquered" if self.dishes_cooked >= self.dishes_total else "in_progress"


@dataclass(frozen=True)
class Totals:
    conquered: int
    total: int
    dishes_cooked: int


def country_progress(player, code=None) -> list[CountryProgress]:
    """Playable countries (or only this one), in passport order: with progress first, then A-Z."""
    playable = Country.objects.playable()
    if code is not None:
        playable = playable.filter(pk=code)
    cooked = dict(
        DishProgress.objects.filter(
            player=player, dish__published=True, best_score__gte=settings.PASSING_SCORE
        )
        .values_list("dish__country")
        .annotate(Count("pk"))
    )
    countries = [
        CountryProgress(
            code=country.pk,
            name=country.name,
            continent_id=country.continent_id,
            dishes_cooked=cooked.get(country.pk, 0),
            dishes_total=country.published_dishes,
        )
        for country in playable
    ]
    return sorted(countries, key=lambda c: (c.dishes_cooked == 0, alphabetical(c.name)))


def alphabetical(name: str) -> str:
    """Sort key that files accented letters under their base letter."""
    decomposed = unicodedata.normalize("NFKD", name)
    return "".join(c for c in decomposed if not unicodedata.combining(c)).casefold()


def totals(countries: list[CountryProgress]) -> Totals:
    return Totals(
        conquered=sum(c.state == "conquered" for c in countries),
        total=len(countries),
        dishes_cooked=sum(c.dishes_cooked for c in countries),
    )


def score_stats(player, countries: list[CountryProgress]) -> tuple[int | None, int | None]:
    """Average and best score. The average only includes dishes that count."""
    stats = DishProgress.objects.filter(
        player=player, dish__published=True, dish__country__in=[c.code for c in countries]
    ).aggregate(
        average=Avg("best_score", filter=Q(best_score__gte=settings.PASSING_SCORE)),
        best=Max("best_score"),
    )
    average = stats["average"]
    return None if average is None else floor(average + 0.5), stats["best"]  # Round half up.


def dish_status(progress: DishProgress | None) -> str:
    if progress is None:
        return "not_cooked"
    return "cooked" if progress.counts else "tried"


def dish_result(progress: DishProgress | None) -> dict:
    """The player's result for one dish, the same in every payload."""
    return {
        "status": dish_status(progress),
        "bestScore": progress.best_score if progress else None,
    }


def streak_weeks(player) -> int:
    streak = Streak.objects.filter(player=player).first()
    return streak.current_weeks(player.local_date()) if streak else 0
