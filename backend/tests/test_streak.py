from datetime import UTC, date, datetime

import pytest

from game.models import Attempt, Streak
from tests.factories import DishFactory

SATURDAY = date(2026, 12, 5)
SUNDAY = date(2026, 12, 6)


def cook(api, make_photo, dish, time_zone):
    response = api.post(
        "/api/v1/attempts",
        {"dishId": dish.pk, "photo": make_photo()},
        format="multipart",
        headers={"X-Time-Zone": time_zone},
    )
    assert response.status_code == 200, response.content
    return response.json()["streakWeeks"]


@pytest.mark.parametrize(
    ("time_zone", "local_date", "weeks"),
    [
        # Sunday 01:00 UTC is still Saturday evening in Lima, but already Sunday in Prague.
        ("America/Lima", SATURDAY, 1),
        ("Europe/Prague", SUNDAY, 2),
    ],
)
def test_week_ends_on_saturday_night_of_the_player(
    api, make_photo, set_now, time_zone, local_date, weeks
):
    dish = DishFactory()
    set_now(datetime(2026, 12, 4, 18, tzinfo=UTC))
    assert cook(api, make_photo, dish, time_zone) == 1

    set_now(datetime(2026, 12, 6, 1, tzinfo=UTC))
    assert cook(api, make_photo, dish, time_zone) == weeks
    assert Attempt.objects.latest("created_at").local_date == local_date


def settings_streak(api):
    return api.get("/api/v1/settings").json()["stats"]["streakWeeks"]


def test_settings_of_a_new_player_without_attempts_have_streak_zero(api, player):
    assert not Attempt.objects.filter(player=player).exists()
    assert not Streak.objects.filter(player=player).exists()
    assert settings_streak(api) == 0

    Streak.objects.create(player=player)  # The empty row that sign-up creates.
    assert settings_streak(api) == 0


def test_settings_of_an_expired_streak_have_streak_zero(api, player, set_now):
    Streak.objects.create(player=player, weeks=3, last_week=date(2026, 11, 29))
    set_now(datetime(2026, 12, 9, 12, tzinfo=UTC))
    assert settings_streak(api) == 3
    set_now(datetime(2026, 12, 16, 12, tzinfo=UTC))
    assert settings_streak(api) == 0


def test_streak_grows_once_per_week_and_restarts_after_a_gap():
    streak = Streak()
    seen = []
    for day in [date(2026, 11, 22), date(2026, 11, 28), date(2026, 11, 29), date(2026, 12, 13)]:
        streak.record(day)
        seen.append(streak.weeks)
    assert seen == [1, 1, 2, 1]


def test_travelling_west_into_the_previous_week_changes_nothing():
    streak = Streak(weeks=2, last_week=SUNDAY)
    streak.record(SATURDAY)
    assert (streak.weeks, streak.last_week) == (2, SUNDAY)


def test_streak_reads_zero_after_a_whole_week_without_cooking():
    streak = Streak(weeks=3, last_week=date(2026, 11, 29))
    assert streak.current_weeks(date(2026, 12, 12)) == 3
    assert streak.current_weeks(date(2026, 12, 13)) == 0
