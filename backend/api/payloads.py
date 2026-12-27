"""Build the data of each payload. `api.serializers` turns it into JSON."""

from accounts.models import Preferences
from content.images import file_url
from content.models import Continent, Dish
from game.models import ManualReview
from game.progress import country_progress, dish_result, score_stats, streak_weeks, totals

DISH_ORDER = ["cooked", "tried", "not_cooked"]


def home(player):
    countries = country_progress(player)
    summary = totals(countries)
    return {
        "version": 1,
        "player": {"xp": player.xp, "level": player.level},
        "progress": {"conquered": summary.conquered, "total": summary.total},
        "countries": [_country(country) for country in countries],
    }


def settings(player):
    countries = country_progress(player)
    summary = totals(countries)
    average, best = score_stats(player, countries)
    preferences = Preferences.objects.filter(player=player).first() or Preferences()
    return {
        "version": 1,
        "profile": {
            "id": player.public_id,
            "displayName": player.display_name,
            "email": player.email or None,
            "avatarUrl": player.avatar_url or None,
            "signInProvider": _sign_in_provider(player),
            "memberSince": player.local_date(player.date_joined),
            "homeCountry": player.home_country_id,
        },
        "stats": {
            "level": player.level,
            "xp": player.xp,
            "dishesCooked": summary.dishes_cooked,
            "averageScore": average,
            "bestScore": best,
            "countriesStarted": sum(c.dishes_cooked > 0 for c in countries),
            "streakWeeks": streak_weeks(player),
        },
        "passport": _summary(summary),
        "preferences": {
            "language": preferences.language,
            "units": preferences.units,
            "defaultServings": preferences.default_servings,
            "diet": preferences.diet,
            "cookingReminders": preferences.cooking_reminders,
        },
        "account": {"profileVisibility": player.profile_visibility, "plan": player.plan},
    }


def passport(player):
    countries = country_progress(player)
    continents = []
    for continent in Continent.objects.all():
        members = [c for c in countries if c.continent_id == continent.pk]
        continents.append(
            {
                "id": continent.pk,
                "name": continent.name,
                **_summary(totals(members)),
                "countries": [{"name": c.name, **_country(c)} for c in members],
            }
        )
    return {"version": 1, "summary": _summary(totals(countries)), "continents": continents}


def passport_country(player, country, absolute_url):
    rows = player.dish_progress.filter(dish__country=country).select_related("best_attempt")
    progress = {row.dish_id: row for row in rows}
    dishes = []
    for dish in country.dishes.filter(published=True).order_by("order", "pk"):
        row = progress.get(dish.pk)
        dishes.append(
            {
                "dishId": dish.pk,
                "name": dish.name,
                **dish_result(row),
                # Signed: works for an hour.
                "photoUrl": _media_url(row.best_attempt.photo, absolute_url) if row else None,
                "cookedAt": row.cooked_at if row else None,
            }
        )
    dishes.sort(key=lambda dish: DISH_ORDER.index(dish["status"]))  # Stable: recipe order stays.
    return {
        "version": 1,
        "code": country.pk,
        "name": country.name,
        "continent": country.continent_id,
        "dishesCooked": sum(dish["status"] == "cooked" for dish in dishes),
        "dishesTotal": len(dishes),
        "dishes": dishes,
    }


def country_dishes(player, country, absolute_url):
    """`country` is its CountryProgress, so state and counts are those of /home."""
    progress = {row.dish_id: row for row in player.dish_progress.filter(dish__country=country.code)}
    dishes = Dish.objects.available().filter(country=country.code).order_by("order", "pk")
    return {
        "version": 1,
        "name": country.name,
        **_country(country),
        "dishes": [_dish_summary(dish, progress.get(dish.pk), absolute_url) for dish in dishes],
    }


def dish_detail(player, dish, absolute_url):
    return {
        "version": 1,
        **_dish_summary(dish, player.dish_progress.filter(dish=dish).first(), absolute_url),
        "about": dish.about,
        "history": dish.history,
        "ingredients": [
            {
                "id": ingredient.key,
                "name": ingredient.name,
                "amount": ingredient.amount,
                "unit": ingredient.unit or None,
                "label": ingredient.label or None,
            }
            for ingredient in dish.ingredients.all()
        ],
    }


def dish_steps(dish, absolute_url):
    return {
        "version": 1,
        "dishId": dish.pk,
        "tools": [tool.name for tool in dish.tools.all()],
        "serve": dish.serve,
        "steps": [
            {
                "text": step.text,
                "ingredients": [row.ingredient.key for row in step.step_ingredients.all()],
                "tip": step.tip or None,
                "image": _media_url(step.image, absolute_url),
                "video": _media_url(step.video, absolute_url),
            }
            for step in dish.steps.all()
        ],
    }


def _dish_summary(dish, progress, absolute_url):
    return {
        "id": dish.pk,
        "name": dish.name,
        "difficulty": dish.difficulty.capitalize(),  # Whatever the case in the database.
        "timeMinutes": dish.minutes,
        "servings": dish.servings,
        "image": _media_url(dish.image, absolute_url),
        **dish_result(progress),
    }


def _media_url(file, absolute_url):
    """A full URL: files on the local disk have only a path."""
    url = file_url(file)
    return url and absolute_url(url)


def attempt_result(player, attempt):
    review = (
        ManualReview.objects.filter(player=player, status=ManualReview.Status.PENDING)
        .select_related("attempt__dish")
        .first()
    )
    return {
        "version": 1,
        "attemptId": attempt.public_id,
        "dishId": attempt.dish_id,
        "score": attempt.final_score,
        "counts": attempt.counts,
        "breakdown": attempt.breakdown,
        "compliment": attempt.compliment,
        "tip": attempt.tip,
        "photoUrl": None,  # In the contract; the passport has the photo.
        "streakWeeks": streak_weeks(player),
        "manualReview": {
            "canRequest": review is None,
            "pending": review
            and {
                "reviewId": review.public_id,
                "attemptId": review.attempt.public_id,
                "dishId": review.attempt.dish_id,
                "dishName": review.attempt.dish.name,
                "requestedAt": player.local_date(review.requested_at),
            },
        },
    }


def review_requested(review):
    return {"version": 1, "reviewId": review.public_id, "status": review.status}


def _country(country):
    return {
        "code": country.code,
        "state": country.state,
        "dishesCooked": country.dishes_cooked,
        "dishesTotal": country.dishes_total,
    }


def _summary(summary):
    return {
        "conquered": summary.conquered,
        "total": summary.total,
        "dishesCooked": summary.dishes_cooked,
    }


def auth_session(session):
    player = session.player
    return {
        "version": 1,
        "accessToken": str(session.access),
        "accessTokenExpiresAt": session.access_expires_at,
        "refreshToken": str(session.refresh),
        "refreshTokenExpiresAt": session.refresh_expires_at,
        "isNewPlayer": session.is_new_player,
        "player": {
            "id": player.public_id,
            "displayName": player.display_name,
            "avatarUrl": player.avatar_url or None,
            "signInProvider": _sign_in_provider(player),
        },
    }


def _sign_in_provider(player):
    identity = player.identities.order_by("pk").first()
    return identity.provider if identity else None
