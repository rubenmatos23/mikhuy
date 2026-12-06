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
from content.models import Country
from game.models import Attempt
from game.services import ReviewNotAllowed, request_review, submit_attempt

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
        data = payloads.passport_country(request.user, country)
        return Response(serializers.PassportCountrySerializer(data).data)


class AttemptCreateView(PlayerView):
    parser_classes = [MultiPartParser]

    @extend_schema(
        operation_id="create_attempt",
        summary="Score a photo of a cooked dish",
        description="Every attempt counts for the weekly streak. The dish counts at 50 or more.",
        tags=["attempts"],
        parameters=[TIME_ZONE_HEADER],
        request={"multipart/form-data": serializers.AttemptRequestSerializer},
        responses={
            200: ok(serializers.AttemptResultSerializer, examples.ATTEMPT_RESULT),
            400: OpenApiResponse(
                OpenApiTypes.OBJECT,
                "Unknown dish or unusable photo",
                [OpenApiExample("No photo", value={"photo": ["No file was submitted."]})],
            ),
            401: UNAUTHORIZED,
        },
    )
    def post(self, request):
        form = serializers.AttemptRequestSerializer(data=request.data)
        form.is_valid(raise_exception=True)
        attempt = submit_attempt(
            request.user, form.validated_data["dishId"], form.validated_data["photo"]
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
