from drf_spectacular.extensions import OpenApiAuthenticationExtension
from drf_spectacular.plumbing import build_bearer_security_scheme_object
from rest_framework.authentication import TokenAuthentication


class BearerTokenAuthentication(TokenAuthentication):
    """The API tokens sent as `Authorization: Bearer <token>`, the header of the app's Ktor client.

    Listed first in settings, so a 401 answers `WWW-Authenticate: Bearer`. The app keeps this header
    when JWT sign-in replaces these tokens.
    """

    keyword = "Bearer"


class BearerTokenScheme(OpenApiAuthenticationExtension):
    """Shows the Bearer form in the API docs next to the `Token` one."""

    target_class = "api.authentication.BearerTokenAuthentication"
    name = "bearerAuth"

    def get_security_definition(self, auto_schema):
        return build_bearer_security_scheme_object(
            header_name="Authorization", token_prefix=self.target.keyword
        )
