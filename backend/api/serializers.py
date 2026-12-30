"""The payloads of docs/api, field by field. Responses and the OpenAPI schema both use these."""

from django.conf import settings
from drf_spectacular.types import OpenApiTypes
from drf_spectacular.utils import extend_schema_field
from rest_framework import serializers

from accounts.models import Player, Preferences, SocialIdentity
from content.models import Dish

COUNTRY_STATES = ["not_started", "in_progress", "conquered"]
DISH_STATUSES = ["cooked", "tried", "not_cooked"]
PHOTO_EXTENSIONS = {"JPEG": ".jpg", "PNG": ".png", "WEBP": ".webp"}


class Payload(serializers.Serializer):
    version = serializers.IntegerField(default=1)


# GET /home


class HomePlayerSerializer(serializers.Serializer):
    xp = serializers.IntegerField()
    level = serializers.IntegerField()


class ProgressSerializer(serializers.Serializer):
    conquered = serializers.IntegerField()
    total = serializers.IntegerField()


class HomeCountrySerializer(serializers.Serializer):
    code = serializers.CharField()
    state = serializers.ChoiceField(COUNTRY_STATES)
    dishesCooked = serializers.IntegerField()
    dishesTotal = serializers.IntegerField()


class HomeSerializer(Payload):
    player = HomePlayerSerializer()
    progress = ProgressSerializer()
    countries = HomeCountrySerializer(many=True)


# GET /settings


class ProfileSerializer(serializers.Serializer):
    id = serializers.CharField()
    displayName = serializers.CharField()
    email = serializers.CharField(allow_null=True)
    avatarUrl = serializers.CharField(allow_null=True)
    signInProvider = serializers.ChoiceField(SocialIdentity.Provider.choices, allow_null=True)
    memberSince = serializers.DateField()
    homeCountry = serializers.CharField(allow_null=True)


class StatsSerializer(serializers.Serializer):
    level = serializers.IntegerField()
    xp = serializers.IntegerField()
    dishesCooked = serializers.IntegerField()
    averageScore = serializers.IntegerField(allow_null=True)
    bestScore = serializers.IntegerField(allow_null=True)
    countriesStarted = serializers.IntegerField()
    streakWeeks = serializers.IntegerField()


class PassportSummarySerializer(ProgressSerializer):
    dishesCooked = serializers.IntegerField()


class PreferencesSerializer(serializers.Serializer):
    language = serializers.CharField()
    units = serializers.ChoiceField(Preferences.Units.choices)
    defaultServings = serializers.IntegerField()
    diet = serializers.ListField(child=serializers.CharField())
    cookingReminders = serializers.BooleanField()


class AccountSerializer(serializers.Serializer):
    profileVisibility = serializers.ChoiceField(Player.Visibility.choices)
    plan = serializers.ChoiceField(Player.Plan.choices)


class SettingsSerializer(Payload):
    profile = ProfileSerializer()
    stats = StatsSerializer()
    passport = PassportSummarySerializer()
    preferences = PreferencesSerializer()
    account = AccountSerializer()


# GET /passport


class PassportListCountrySerializer(serializers.Serializer):
    code = serializers.CharField()
    name = serializers.CharField()
    state = serializers.ChoiceField(COUNTRY_STATES)
    dishesCooked = serializers.IntegerField()
    dishesTotal = serializers.IntegerField()


class ContinentSerializer(serializers.Serializer):
    id = serializers.CharField()
    name = serializers.CharField()
    conquered = serializers.IntegerField()
    total = serializers.IntegerField()
    dishesCooked = serializers.IntegerField()
    countries = PassportListCountrySerializer(many=True)


class PassportSerializer(Payload):
    summary = PassportSummarySerializer()
    continents = ContinentSerializer(many=True)


# GET /passport/countries/{code}


class PassportDishSerializer(serializers.Serializer):
    dishId = serializers.CharField()
    name = serializers.CharField()
    status = serializers.ChoiceField(DISH_STATUSES)
    bestScore = serializers.IntegerField(allow_null=True)
    photoUrl = serializers.CharField(allow_null=True)
    cookedAt = serializers.DateField(allow_null=True)


class PassportCountrySerializer(Payload):
    code = serializers.CharField()
    name = serializers.CharField()
    continent = serializers.CharField()
    dishesCooked = serializers.IntegerField()
    dishesTotal = serializers.IntegerField()
    dishes = PassportDishSerializer(many=True)


# GET /countries/{code}/dishes


class DishSummarySerializer(serializers.Serializer):
    id = serializers.CharField()
    name = serializers.CharField()
    difficulty = serializers.ChoiceField(Dish.Difficulty.values)
    timeMinutes = serializers.IntegerField()
    servings = serializers.IntegerField()
    image = serializers.CharField(allow_null=True)
    status = serializers.ChoiceField(DISH_STATUSES)
    bestScore = serializers.IntegerField(allow_null=True)


class CountryDishesSerializer(Payload):
    code = serializers.CharField()
    name = serializers.CharField()
    state = serializers.ChoiceField(COUNTRY_STATES)
    dishesCooked = serializers.IntegerField()
    dishesTotal = serializers.IntegerField()
    dishes = DishSummarySerializer(many=True)


# GET /dishes/{dishId}


@extend_schema_field(OpenApiTypes.DOUBLE)
class AmountField(serializers.Field):
    """A decimal as the shortest JSON number: 400 and 1.2, not "400.000" or 400.0."""

    def to_representation(self, value):
        return int(value) if value == int(value) else float(value)


class IngredientSerializer(serializers.Serializer):
    id = serializers.CharField()
    name = serializers.CharField()
    amount = AmountField(allow_null=True)
    unit = serializers.CharField(allow_null=True)
    label = serializers.CharField(allow_null=True)


class DishSerializer(Payload, DishSummarySerializer):
    about = serializers.CharField()
    history = serializers.CharField()
    ingredients = IngredientSerializer(many=True)


# GET /dishes/{dishId}/steps


class StepSerializer(serializers.Serializer):
    text = serializers.CharField()
    ingredients = serializers.ListField(child=serializers.CharField())
    tip = serializers.CharField(allow_null=True)
    image = serializers.CharField(allow_null=True)
    video = serializers.CharField(allow_null=True)


class DishStepsSerializer(Payload):
    dishId = serializers.CharField()
    tools = serializers.ListField(child=serializers.CharField())
    serve = serializers.CharField()
    steps = StepSerializer(many=True)


# POST /attempts


class AttemptRequestSerializer(serializers.Serializer):
    dishId = serializers.PrimaryKeyRelatedField(
        queryset=Dish.objects.available(),
    )
    photo = serializers.ImageField(
        required=False,
        help_text="JPEG, PNG or WebP, at most 10 MB. Required unless `simulatedScore` is sent.",
    )
    simulatedScore = serializers.IntegerField(
        required=False,
        min_value=0,
        max_value=100,
        help_text="Testing only: the score to give, without AI. The photo is then optional. "
        "Refused with `simulated_score_disabled` where the server does not allow it.",
    )

    def __init__(self, *args, **kwargs):
        super().__init__(*args, **kwargs)
        if hasattr(self, "initial_data"):
            simulated = "simulatedScore" in self.initial_data
            self.fields["photo"].required = not simulated
            # Required once sent: an empty form value of an optional field counts as not sent.
            self.fields["simulatedScore"].required = simulated

    def validate_photo(self, photo):
        if photo.size > settings.MAX_PHOTO_BYTES:
            raise serializers.ValidationError("The photo is too large.")
        extension = PHOTO_EXTENSIONS.get(photo.image.format)
        if extension is None:
            raise serializers.ValidationError("Send a JPEG, PNG or WebP photo.")
        photo.name = f"photo{extension}"  # What the file is, not what the client called it.
        photo.content_type = photo.image.get_format_mimetype()  # Kept by the storage.
        return photo


class BreakdownSerializer(serializers.Serializer):
    resemblance = serializers.IntegerField()
    presentation = serializers.IntegerField()
    doneness = serializers.IntegerField()


class PendingReviewSerializer(serializers.Serializer):
    reviewId = serializers.CharField()
    attemptId = serializers.CharField()
    dishId = serializers.CharField()
    dishName = serializers.CharField()
    requestedAt = serializers.DateField()


class ManualReviewStateSerializer(serializers.Serializer):
    canRequest = serializers.BooleanField()
    pending = PendingReviewSerializer(allow_null=True)


class AttemptResultSerializer(Payload):
    attemptId = serializers.CharField()
    dishId = serializers.CharField()
    score = serializers.IntegerField()
    counts = serializers.BooleanField()
    breakdown = BreakdownSerializer()
    compliment = serializers.CharField()
    tip = serializers.CharField()
    photoUrl = serializers.CharField(allow_null=True)
    streakWeeks = serializers.IntegerField()
    manualReview = ManualReviewStateSerializer()


# POST /attempts/{attemptId}/review


class ReviewRequestedSerializer(Payload):
    reviewId = serializers.CharField()
    status = serializers.ChoiceField(["pending"])


class ErrorSerializer(serializers.Serializer):
    detail = serializers.CharField()


class ErrorCodeSerializer(Payload):
    error = serializers.CharField()


class RetakeNeededSerializer(ErrorCodeSerializer):
    reason = serializers.ChoiceField(
        ["not_food", "wrong_dish", "not_a_real_dish", "duplicate_photo"]
    )


class LimitReachedSerializer(ErrorCodeSerializer):
    resetsAt = serializers.DateTimeField(
        required=False, help_text="Next local midnight. Only with `retake_limit_reached`."
    )


# /auth/*


class GoogleSignInSerializer(serializers.Serializer):
    idToken = serializers.CharField()


class FullNameSerializer(serializers.Serializer):
    givenName = serializers.CharField(allow_null=True, allow_blank=True, required=False)
    familyName = serializers.CharField(allow_null=True, allow_blank=True, required=False)


class AppleSignInSerializer(serializers.Serializer):
    identityToken = serializers.CharField()
    nonce = serializers.CharField(trim_whitespace=False)
    fullName = FullNameSerializer(allow_null=True, required=False)


class RefreshTokenSerializer(serializers.Serializer):
    refreshToken = serializers.CharField()


class SessionPlayerSerializer(serializers.Serializer):
    id = serializers.CharField()
    displayName = serializers.CharField()
    avatarUrl = serializers.CharField(allow_null=True)
    signInProvider = serializers.ChoiceField(SocialIdentity.Provider.choices, allow_null=True)


class AuthSessionSerializer(Payload):
    accessToken = serializers.CharField()
    accessTokenExpiresAt = serializers.DateTimeField()
    refreshToken = serializers.CharField()
    refreshTokenExpiresAt = serializers.DateTimeField()
    isNewPlayer = serializers.BooleanField()
    player = SessionPlayerSerializer()
