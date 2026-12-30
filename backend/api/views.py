from django.conf import settings
from django.core.exceptions import ValidationError
from django.db import connection
from django.http import HttpResponse
from django.shortcuts import get_object_or_404
from drf_spectacular.types import OpenApiTypes
from drf_spectacular.utils import OpenApiExample, OpenApiParameter, OpenApiResponse, extend_schema
from rest_framework import status
from rest_framework.parsers import MultiPartParser
from rest_framework.response import Response
from rest_framework.views import APIView

from api import examples, payloads, serializers
from api.errors import error_body, error_docs
from content.models import Country, Dish
from game.models import Attempt
from game.progress import country_progress
from game.scoring import RetakeNeeded, ScoringUnavailable
from game.services import (
    RetakeLimitReached,
    ReviewNotAllowed,
    ScoringLimitReached,
    request_review,
    submit_attempt,
)

TIME_ZONE_HEADER = OpenApiParameter(
    "X-Time-Zone",
    str,
    OpenApiParameter.HEADER,
    description="IANA time zone of the device. Stored on the player; invalid values are ignored.",
    examples=[OpenApiExample("Lima", value="America/Lima")],
)


def ok(serializer, example, description=""):
    return OpenApiResponse(
        serializer, description, [OpenApiExample("Contract (docs/api)", value=example)]
    )


def error(description, detail):
    return OpenApiResponse(
        serializers.ErrorSerializer,
        description,
        [OpenApiExample(description, value={"detail": detail})],
    )


REVIEW_CONFLICT = "A review is already pending, or this attempt was already reviewed."
COUNTRY_NOT_FOUND = "country_not_found"
DISH_NOT_FOUND = "dish_not_found"
SIMULATED_SCORE_DISABLED = "simulated_score_disabled"
RETAKE_NEEDED = "retake_needed"
RETAKE_LIMIT_REACHED = "retake_limit_reached"
SCORING_LIMIT_REACHED = "scoring_limit_reached"
SCORING_UNAVAILABLE = "scoring_unavailable"
UNAUTHORIZED = error("No valid token", "Authentication credentials were not provided.")


class PlayerView(APIView):
    """Base of every endpoint: a signed-in player, with the time zone of this request."""

    def initial(self, request, *args, **kwargs):
        super().initial(request, *args, **kwargs)
        player, time_zone = request.user, request.client_time_zone
        if time_zone and time_zone != player.time_zone:
            player.time_zone = time_zone
            player.save(update_fields=["time_zone"])


class HomeView(PlayerView):
    @extend_schema(
        operation_id="home",
        summary="World map and its top bar",
        tags=["home"],
        parameters=[TIME_ZONE_HEADER],
        responses={200: ok(serializers.HomeSerializer, examples.HOME), 401: UNAUTHORIZED},
    )
    def get(self, request):
        return Response(serializers.HomeSerializer(payloads.home(request.user)).data)


class SettingsView(PlayerView):
    @extend_schema(
        operation_id="settings",
        summary="Profile, stats and preferences",
        tags=["settings"],
        parameters=[TIME_ZONE_HEADER],
        responses={200: ok(serializers.SettingsSerializer, examples.SETTINGS), 401: UNAUTHORIZED},
    )
    def get(self, request):
        return Response(serializers.SettingsSerializer(payloads.settings(request.user)).data)


class PassportView(PlayerView):
    @extend_schema(
        operation_id="passport",
        summary="Continents and their countries",
        description="Countries with progress come first, then A-Z.",
        tags=["passport"],
        parameters=[TIME_ZONE_HEADER],
        responses={200: ok(serializers.PassportSerializer, examples.PASSPORT), 401: UNAUTHORIZED},
    )
    def get(self, request):
        return Response(serializers.PassportSerializer(payloads.passport(request.user)).data)


class PassportCountryView(PlayerView):
    @extend_schema(
        operation_id="passport_country",
        summary="The dishes of one country",
        description="Sorted: cooked, tried, not cooked.",
        tags=["passport"],
        parameters=[
            TIME_ZONE_HEADER,
            OpenApiParameter(
                "code",
                str,
                OpenApiParameter.PATH,
                description="ISO 3166-1 alpha-3 code",
                examples=[OpenApiExample("Italy", value="ITA")],
            ),
        ],
        responses={
            200: ok(serializers.PassportCountrySerializer, examples.PASSPORT_COUNTRY),
            401: UNAUTHORIZED,
            404: error("Unknown country", "No Country matches the given query."),
        },
    )
    def get(self, request, code):
        country = get_object_or_404(Country.objects.playable(), pk=code)
        data = payloads.passport_country(request.user, country, request.build_absolute_uri)
        return Response(serializers.PassportCountrySerializer(data).data)


def not_found(code):
    return Response(error_body(code), status=status.HTTP_404_NOT_FOUND)


class CountryDishesView(PlayerView):
    @extend_schema(
        operation_id="country_dishes",
        summary="The 5 dishes of a country, in recipe order",
        tags=["recipes"],
        parameters=[
            TIME_ZONE_HEADER,
            OpenApiParameter(
                "code",
                str,
                OpenApiParameter.PATH,
                description="ISO 3166-1 alpha-3 code",
                examples=[OpenApiExample("Italy", value="ITA")],
            ),
        ],
        responses={
            200: ok(serializers.CountryDishesSerializer, examples.COUNTRY_DISHES),
            401: UNAUTHORIZED,
            404: error_docs("Unknown or unpublished country", COUNTRY_NOT_FOUND),
        },
    )
    def get(self, request, code):
        countries = country_progress(request.user, code)
        if not countries:
            return not_found(COUNTRY_NOT_FOUND)
        data = payloads.country_dishes(request.user, countries[0], request.build_absolute_uri)
        return Response(serializers.CountryDishesSerializer(data).data)


DISH_ID = OpenApiParameter(
    "dishId",
    str,
    OpenApiParameter.PATH,
    examples=[OpenApiExample("Carbonara", value="ita-carbonara")],
)


class DishView(PlayerView):
    @extend_schema(
        operation_id="dish",
        summary="Dish detail with its ingredients",
        description="An ingredient has an `amount` for `servings` people, or a `label`.",
        tags=["recipes"],
        parameters=[TIME_ZONE_HEADER, DISH_ID],
        responses={
            200: ok(serializers.DishSerializer, examples.DISH),
            401: UNAUTHORIZED,
            404: error_docs("Unknown or unpublished dish", DISH_NOT_FOUND),
        },
    )
    def get(self, request, dishId):
        dish = Dish.objects.available().prefetch_related("ingredients").filter(pk=dishId).first()
        if dish is None:
            return not_found(DISH_NOT_FOUND)
        data = payloads.dish_detail(request.user, dish, request.build_absolute_uri)
        return Response(serializers.DishSerializer(data).data)


class DishStepsView(PlayerView):
    @extend_schema(
        operation_id="dish_steps",
        summary="Cook mode: tools and steps",
        description="`ingredients` of a step are ingredient ids of the same dish.",
        tags=["recipes"],
        parameters=[TIME_ZONE_HEADER, DISH_ID],
        responses={
            200: ok(serializers.DishStepsSerializer, examples.DISH_STEPS),
            401: UNAUTHORIZED,
            404: error_docs("Unknown or unpublished dish", DISH_NOT_FOUND),
        },
    )
    def get(self, request, dishId):
        dish = (
            Dish.objects.available()
            .prefetch_related("tools", "steps__step_ingredients__ingredient")
            .filter(pk=dishId)
            .first()
        )
        if dish is None:
            return not_found(DISH_NOT_FOUND)
        data = payloads.dish_steps(dish, request.build_absolute_uri)
        return Response(serializers.DishStepsSerializer(data).data)


class AttemptCreateView(PlayerView):
    parser_classes = [MultiPartParser]

    @extend_schema(
        operation_id="create_attempt",
        summary="Score a photo of a cooked dish",
        description="Every scored attempt counts for the weekly streak. The dish counts at 50 or "
        "more. Any answer other than 200 saves no attempt. Days are the player's local days.",
        tags=["attempts"],
        parameters=[TIME_ZONE_HEADER],
        request={"multipart/form-data": serializers.AttemptRequestSerializer},
        responses={
            200: ok(serializers.AttemptResultSerializer, examples.ATTEMPT_RESULT),
            400: OpenApiResponse(
                OpenApiTypes.OBJECT,
                "Unknown dish, unusable photo, or a simulated score that is invalid or not allowed",
                [
                    OpenApiExample("No photo", value={"photo": ["No file was submitted."]}),
                    OpenApiExample(
                        "Simulated scores are off", value=error_body(SIMULATED_SCORE_DISABLED)
                    ),
                ],
            ),
            401: UNAUTHORIZED,
            422: OpenApiResponse(
                serializers.RetakeNeededSerializer,
                "The photo cannot be scored: ask for another one. Does not use up a scored photo.",
                [
                    OpenApiExample(reason, value=error_body(RETAKE_NEEDED, reason=reason))
                    for reason in ("not_food", "wrong_dish", "not_a_real_dish", "duplicate_photo")
                ],
            ),
            429: OpenApiResponse(
                serializers.LimitReachedSerializer,
                "A daily limit is reached: the scored photos of the player's plan, or the retakes",
                [
                    OpenApiExample(
                        "No scored photos left today", value=error_body(SCORING_LIMIT_REACHED)
                    ),
                    OpenApiExample(
                        "No retakes left today",
                        value=error_body(RETAKE_LIMIT_REACHED, resetsAt="2026-12-06T05:00:00Z"),
                    ),
                ],
            ),
            503: error_docs(
                "The AI gave no usable answer: try again. Counts for no limit", SCORING_UNAVAILABLE
            ),
        },
    )
    def post(self, request):
        if "simulatedScore" in request.data and not settings.ALLOW_SIMULATED_SCORE:
            return Response(
                error_body(SIMULATED_SCORE_DISABLED), status=status.HTTP_400_BAD_REQUEST
            )
        form = serializers.AttemptRequestSerializer(data=request.data)
        form.is_valid(raise_exception=True)
        try:
            attempt = submit_attempt(
                request.user,
                form.validated_data["dishId"],
                photo=form.validated_data.get("photo"),
                simulated_score=form.validated_data.get("simulatedScore"),
            )
        except ValidationError as error:
            return Response({"photo": error.messages}, status=status.HTTP_400_BAD_REQUEST)
        except RetakeNeeded as retake:
            body = error_body(RETAKE_NEEDED, reason=retake.reason)
            return Response(body, status=status.HTTP_422_UNPROCESSABLE_ENTITY)
        except ScoringLimitReached:
            return Response(
                error_body(SCORING_LIMIT_REACHED), status=status.HTTP_429_TOO_MANY_REQUESTS
            )
        except RetakeLimitReached as limit:
            body = error_body(RETAKE_LIMIT_REACHED, resetsAt=limit.resets_at)
            return Response(body, status=status.HTTP_429_TOO_MANY_REQUESTS)
        except ScoringUnavailable:
            return Response(
                error_body(SCORING_UNAVAILABLE), status=status.HTTP_503_SERVICE_UNAVAILABLE
            )
        data = payloads.attempt_result(request.user, attempt)
        return Response(serializers.AttemptResultSerializer(data).data)


class ReviewRequestView(PlayerView):
    @extend_schema(
        operation_id="request_review",
        summary="Request a manual review",
        description="Sends the attempt to a person on the team. One pending review per player.",
        tags=["attempts"],
        parameters=[
            TIME_ZONE_HEADER,
            OpenApiParameter("attemptId", str, OpenApiParameter.PATH, description="As att_0042"),
        ],
        request=None,
        responses={
            201: ok(serializers.ReviewRequestedSerializer, examples.REVIEW_REQUESTED),
            401: UNAUTHORIZED,
            404: error("Not an attempt of this player", "No Attempt matches the given query."),
            409: error(
                "A review is already pending, or this attempt was already reviewed",
                REVIEW_CONFLICT,
            ),
        },
    )
    def post(self, request, attemptId):
        attempt = get_object_or_404(Attempt, player=request.user, public_id=attemptId)
        try:
            review = request_review(attempt)
        except ReviewNotAllowed:
            return Response({"detail": REVIEW_CONFLICT}, status=status.HTTP_409_CONFLICT)
        return Response(
            serializers.ReviewRequestedSerializer(payloads.review_requested(review)).data,
            status=status.HTTP_201_CREATED,
        )


def healthz(request):
    with connection.cursor() as cursor:
        cursor.execute("SELECT 1")
    return HttpResponse("ok", content_type="text/plain")
