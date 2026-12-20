"""Sign-in, token renewal and sign-out (docs/api/AUTH.md)."""

from drf_spectacular.types import OpenApiTypes
from drf_spectacular.utils import OpenApiExample, OpenApiResponse, extend_schema
from rest_framework import status
from rest_framework.response import Response
from rest_framework.views import APIView

from accounts import provider_tokens, sessions
from api import examples, payloads, serializers
from api.throttling import AuthRateThrottle

TOKEN_INVALID = "provider_token_invalid"
PROVIDER_UNAVAILABLE = "provider_unavailable"
SESSION_EXPIRED = "session_expired"


def error_body(code):
    return {"version": 1, "error": code}


def error_docs(description, code):
    return OpenApiResponse(
        serializers.AuthErrorSerializer,
        description,
        [OpenApiExample(description, value=error_body(code))],
    )


SESSION = OpenApiResponse(
    serializers.AuthSessionSerializer,
    "A new session",
    [OpenApiExample("Contract (docs/api)", value=examples.AUTH_SESSION)],
)


def bad_request(field):
    return OpenApiResponse(
        OpenApiTypes.OBJECT,
        "A field is missing",
        [OpenApiExample("No token", value={field: ["This field is required."]})],
    )


TOO_MANY = OpenApiResponse(
    serializers.ErrorSerializer,
    "Too many requests from this address",
    [OpenApiExample("Throttled", value={"detail": "Request was throttled."})],
)
SIGN_IN_RESPONSES = {
    200: SESSION,
    401: error_docs("The provider's token is invalid or expired", TOKEN_INVALID),
    429: TOO_MANY,
    503: error_docs("The provider's keys could not be fetched", PROVIDER_UNAVAILABLE),
}


class AuthView(APIView):
    """Open to everyone: the token in the body is the proof."""

    authentication_classes = []
    permission_classes = []
    throttle_classes = [AuthRateThrottle]
    request_serializer = None

    def validated(self):
        form = self.request_serializer(data=self.request.data)
        form.is_valid(raise_exception=True)
        return form.validated_data


def session_response(session):
    return Response(serializers.AuthSessionSerializer(payloads.auth_session(session)).data)


class SignInView(AuthView):
    def verify(self, data) -> provider_tokens.ProviderUser:
        raise NotImplementedError

    def sign_in(self):
        data = self.validated()
        try:
            return session_response(sessions.sign_in(self.verify(data)))
        except (provider_tokens.InvalidProviderToken, sessions.PlayerInactive):
            return Response(error_body(TOKEN_INVALID), status=status.HTTP_401_UNAUTHORIZED)
        except provider_tokens.ProviderUnavailable:
            return Response(
                error_body(PROVIDER_UNAVAILABLE), status=status.HTTP_503_SERVICE_UNAVAILABLE
            )


class GoogleSignInView(SignInView):
    request_serializer = serializers.GoogleSignInSerializer

    def verify(self, data):
        return provider_tokens.verify_google(data["idToken"])

    @extend_schema(
        operation_id="sign_in_google",
        summary="Sign in with Google",
        tags=["auth"],
        auth=[],
        request=serializers.GoogleSignInSerializer,
        responses={**SIGN_IN_RESPONSES, 400: bad_request("idToken")},
        examples=[OpenApiExample("Google", value=examples.GOOGLE_SIGN_IN, request_only=True)],
    )
    def post(self, request):
        return self.sign_in()


class AppleSignInView(SignInView):
    request_serializer = serializers.AppleSignInSerializer

    def verify(self, data):
        full_name = data.get("fullName") or {}
        parts = [full_name.get("givenName"), full_name.get("familyName")]
        name = " ".join(part for part in parts if part)
        return provider_tokens.verify_apple(data["identityToken"], data["nonce"], name)

    @extend_schema(
        operation_id="sign_in_apple",
        summary="Sign in with Apple",
        description=(
            "`nonce` is the raw value; Apple gets its SHA-256 as lowercase hex. "
            "`fullName` is null except the first time."
        ),
        tags=["auth"],
        auth=[],
        request=serializers.AppleSignInSerializer,
        responses={**SIGN_IN_RESPONSES, 400: bad_request("identityToken")},
        examples=[OpenApiExample("Apple", value=examples.APPLE_SIGN_IN, request_only=True)],
    )
    def post(self, request):
        return self.sign_in()


class RefreshView(AuthView):
    request_serializer = serializers.RefreshTokenSerializer

    @extend_schema(
        operation_id="refresh_session",
        summary="New access and refresh token",
        description="A refresh token works once.",
        tags=["auth"],
        auth=[],
        request=serializers.RefreshTokenSerializer,
        responses={
            200: SESSION,
            400: bad_request("refreshToken"),
            401: error_docs("The refresh token expired, was revoked or used", SESSION_EXPIRED),
            429: TOO_MANY,
        },
        examples=[OpenApiExample("Refresh", value=examples.REFRESH_TOKEN, request_only=True)],
    )
    def post(self, request):
        try:
            return session_response(sessions.refresh_session(self.validated()["refreshToken"]))
        except sessions.SessionExpired:
            return Response(error_body(SESSION_EXPIRED), status=status.HTTP_401_UNAUTHORIZED)


class LogoutView(AuthView):
    request_serializer = serializers.RefreshTokenSerializer

    @extend_schema(
        operation_id="logout",
        summary="Sign out",
        description="Revokes the refresh token. Also 204 when it no longer worked.",
        tags=["auth"],
        auth=[],
        request=serializers.RefreshTokenSerializer,
        responses={204: None, 400: bad_request("refreshToken"), 429: TOO_MANY},
        examples=[OpenApiExample("Sign out", value=examples.REFRESH_TOKEN, request_only=True)],
    )
    def post(self, request):
        sessions.sign_out(self.validated()["refreshToken"])
        return Response(status=status.HTTP_204_NO_CONTENT)
