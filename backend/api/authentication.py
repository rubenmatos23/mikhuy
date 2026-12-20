from django.conf import settings
from drf_spectacular.extensions import OpenApiAuthenticationExtension
from drf_spectacular.plumbing import build_bearer_security_scheme_object
from rest_framework.authentication import TokenAuthentication
from rest_framework_simplejwt.authentication import JWTAuthentication
from rest_framework_simplejwt.exceptions import InvalidToken


class DevTokenAuthentication(TokenAuthentication):
    """`Authorization: Token <token>` with a token of `seed_demo`. Only with ALLOW_DEV_TOKENS."""

    def authenticate(self, request):
        return super().authenticate(request) if settings.ALLOW_DEV_TOKENS else None


class DevBearerTokenAuthentication(DevTokenAuthentication):
    keyword = "Bearer"


class BearerAuthentication(JWTAuthentication):
    """`Authorization: Bearer <access token>`: the JWT of a signed-in player.

    With ALLOW_DEV_TOKENS, a value that cannot be a JWT is tried as a development token. A JWT
    always contains dots and a development token (hex digits) never does, so a refused JWT is
    never looked up as one.
    """

    def authenticate(self, request):
        try:
            return super().authenticate(request)
        except InvalidToken:
            token = self.get_raw_token(self.get_header(request))
            if not settings.ALLOW_DEV_TOKENS or b"." in token:
                raise
            return DevBearerTokenAuthentication().authenticate(request)


class BearerScheme(OpenApiAuthenticationExtension):
    """The Bearer form in the API docs, next to the `Token` one."""

    target_class = "api.authentication.BearerAuthentication"
    name = "bearerAuth"

    def get_security_definition(self, auto_schema):
        return build_bearer_security_scheme_object(
            header_name="Authorization", token_prefix="Bearer", bearer_format="JWT"
        )
