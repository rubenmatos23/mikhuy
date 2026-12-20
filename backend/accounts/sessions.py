"""Sign-in and our own tokens (docs/api/AUTH.md)."""

from dataclasses import dataclass
from datetime import UTC, datetime

from django.db import IntegrityError, transaction
from rest_framework_simplejwt.exceptions import TokenError
from rest_framework_simplejwt.tokens import AccessToken, RefreshToken

from accounts.models import Player, Preferences, SocialIdentity
from accounts.provider_tokens import ProviderUser
from accounts.public_ids import next_public_id
from game.models import Streak


class SessionExpired(Exception):
    """The refresh token is invalid, expired, revoked or already used, or the player is gone."""


class PlayerInactive(Exception):
    """The account was deactivated in the admin."""


@dataclass(frozen=True)
class Session:
    player: Player
    access: AccessToken
    refresh: RefreshToken
    is_new_player: bool = False

    @property
    def access_expires_at(self) -> datetime:
        return datetime.fromtimestamp(self.access["exp"], UTC)

    @property
    def refresh_expires_at(self) -> datetime:
        return datetime.fromtimestamp(self.refresh["exp"], UTC)


def sign_in(user: ProviderUser) -> Session:
    player, created = _find_or_create_player(user)
    if not player.is_active:
        raise PlayerInactive
    return _new_session(player, created)


@transaction.atomic
def refresh_session(raw_token: str) -> Session:
    """Exchange a refresh token for a new session. It works once, also for simultaneous requests."""
    try:
        token = RefreshToken(raw_token)
    except TokenError as error:
        raise SessionExpired from error
    _, first_use = token.blacklist()
    player = Player.objects.filter(pk=token["user_id"], is_active=True).first()
    if not first_use or player is None:
        raise SessionExpired
    return _new_session(player)


def sign_out(raw_token: str) -> None:
    """Revoke a refresh token. One that no longer works needs nothing."""
    try:
        RefreshToken(raw_token).blacklist()
    except TokenError:
        pass


def _new_session(player, is_new_player=False):
    refresh = RefreshToken.for_user(player)
    return Session(player, refresh.access_token, refresh, is_new_player)


def _find_or_create_player(user):
    """Only the provider's user id counts: equal e-mail addresses never join two accounts."""
    player = _find_player(user)
    if player is None:
        try:
            return _create_player(user), True
        except IntegrityError:  # The same person signed in twice at once: use the other one.
            player = _find_player(user)
            if player is None:
                raise
    if user.name and not player.display_name:
        player.display_name = _fitting_name(user)
        player.save(update_fields=["display_name"])
    return player, False


def _find_player(user):
    identity = SocialIdentity.objects.filter(provider=user.provider, subject=user.subject)
    return Player.objects.filter(identities__in=identity).first()


@transaction.atomic
def _create_player(user):
    public_id = next_public_id(Player.PUBLIC_ID_PREFIX)
    avatar_fits = len(user.avatar_url) <= Player._meta.get_field("avatar_url").max_length
    player = Player(
        public_id=public_id,
        username=public_id,
        email=user.email,
        display_name=_fitting_name(user),
        avatar_url=user.avatar_url if avatar_fits else "",
    )
    player.set_unusable_password()
    player.save()
    SocialIdentity.objects.create(
        player=player, provider=user.provider, subject=user.subject, email=user.email
    )
    Preferences.objects.create(player=player)
    Streak.objects.create(player=player)
    return player


def _fitting_name(user):
    return user.name[: Player._meta.get_field("display_name").max_length]
