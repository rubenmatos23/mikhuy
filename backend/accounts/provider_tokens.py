"""Verify the token of a sign-in provider (docs/architecture.md 2.6)."""

import hashlib
import logging
from dataclasses import dataclass
from functools import partial

import jwt
from django.conf import settings
from google.auth import exceptions as google_errors
from google.auth.transport.requests import Request
from google.oauth2 import id_token as google_id_token

logger = logging.getLogger(__name__)

APPLE_ISSUER = "https://appleid.apple.com"
APPLE_KEYS_URL = "https://appleid.apple.com/auth/keys"
TIMEOUT_SECONDS = 10
CLOCK_SKEW_SECONDS = 10

# Keeps Apple's keys for an hour; an unknown key id fetches them again.
apple_keys = jwt.PyJWKClient(APPLE_KEYS_URL, lifespan=3600, timeout=TIMEOUT_SECONDS)


class InvalidProviderToken(Exception):
    """Wrong signature, issuer, audience or nonce, or expired."""


class ProviderUnavailable(Exception):
    """The provider's public keys could not be fetched, so the token could not be checked."""


@dataclass(frozen=True)
class ProviderUser:
    provider: str
    subject: str
    email: str = ""
    name: str = ""
    avatar_url: str = ""


def verify_google(token: str) -> ProviderUser:
    _require_client_ids("GOOGLE_CLIENT_IDS")
    try:
        claims = google_id_token.verify_oauth2_token(
            token,
            partial(Request(), timeout=TIMEOUT_SECONDS),
            audience=settings.GOOGLE_CLIENT_IDS,
            clock_skew_in_seconds=CLOCK_SKEW_SECONDS,
        )
    except google_errors.TransportError as error:
        raise _unavailable("Google", error) from error
    except google_errors.MalformedError as error:
        # Its message repeats the token, so it is not logged.
        raise _invalid("Google", "malformed token") from error
    except (ValueError, google_errors.GoogleAuthError, jwt.PyJWTError) as error:
        raise _invalid("Google", error) from error
    return ProviderUser(
        provider="google",
        subject=claims["sub"],
        email=claims.get("email") or "",
        name=claims.get("name") or "",
        avatar_url=claims.get("picture") or "",
    )


def verify_apple(token: str, nonce: str, name: str = "") -> ProviderUser:
    """`nonce` is the raw value: the app gives Apple its SHA-256 as lowercase hex."""
    _require_client_ids("APPLE_CLIENT_IDS")
    try:
        claims = jwt.decode(
            token,
            apple_keys.get_signing_key_from_jwt(token).key,
            algorithms=["RS256"],
            audience=settings.APPLE_CLIENT_IDS,
            issuer=APPLE_ISSUER,
            leeway=CLOCK_SKEW_SECONDS,
            options={"require": ["iss", "aud", "exp", "iat", "sub", "nonce"]},
        )
    except jwt.PyJWKClientConnectionError as error:
        raise _unavailable("Apple", error) from error
    except jwt.PyJWTError as error:
        raise _invalid("Apple", error) from error
    if claims["nonce"] != hashlib.sha256(nonce.encode()).hexdigest():
        raise _invalid("Apple", "wrong nonce")
    return ProviderUser(
        provider="apple", subject=claims["sub"], email=claims.get("email") or "", name=name
    )


def _require_client_ids(setting):
    # Without them the audience could not be checked, so every token is refused.
    if not getattr(settings, setting):
        logger.error("%s is not set: sign-in with this provider is off.", setting)
        raise InvalidProviderToken(setting)


def _invalid(provider, reason):
    logger.warning("%s token refused: %r", provider, str(reason)[:200])
    return InvalidProviderToken(provider)


def _unavailable(provider, error):
    logger.error("Could not fetch the keys of %s: %r", provider, str(error)[:200])
    return ProviderUnavailable(provider)
