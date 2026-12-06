from datetime import UTC, date, datetime, time

import factory

from accounts.models import Player
from content.models import Continent, Country, Dish
from game.models import Attempt
from game.services import refresh_dish_progress


class PlayerFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = Player

    username = factory.Sequence(lambda n: f"player{n}")
    display_name = "Test player"


class ContinentFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = Continent
        django_get_or_create = ["id"]

    id = "europe"
    name = factory.LazyAttribute(lambda c: c.id.replace("-", " ").title())


class CountryFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = Country

    code = factory.Sequence(lambda n: f"{n:03d}")
    name = factory.LazyAttribute(lambda c: f"Country {c.code}")
    continent = factory.SubFactory(ContinentFactory)
    published = True


class DishFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = Dish

    id = factory.LazyAttribute(lambda d: f"{d.country.code.lower()}-{d.order}")
    country = factory.SubFactory(CountryFactory)
    order = factory.Sequence(lambda n: n)
    name = factory.LazyAttribute(lambda d: f"Dish {d.id}")
    published = True


class AttemptFactory(factory.django.DjangoModelFactory):
    """An attempt, with the player's progress updated as the real service does."""

    class Meta:
        model = Attempt
        skip_postgeneration_save = True

    player = factory.SubFactory(PlayerFactory)
    dish = factory.SubFactory(DishFactory)
    ai_score = 80
    final_score = factory.SelfAttribute("ai_score")
    breakdown = {"resemblance": 80, "presentation": 80, "doneness": 80}
    compliment = "Nice."
    tip = "More light."
    ai_model = "test"
    local_date = date(2026, 11, 10)
    created_at = factory.LazyAttribute(
        lambda a: datetime.combine(a.local_date, time(12), tzinfo=UTC)
    )

    @factory.post_generation
    def progress(attempt, create, extracted, **kwargs):
        refresh_dish_progress(attempt.player, attempt.dish)


def country_with_dishes(cooked_by=None, cooked=0, dishes=5, **kwargs):
    country = CountryFactory(**kwargs)
    for order in range(1, dishes + 1):
        dish = DishFactory(country=country, order=order)
        if order <= cooked:
            AttemptFactory(player=cooked_by, dish=dish)
    return country
