from rest_framework.throttling import AnonRateThrottle


class AuthRateThrottle(AnonRateThrottle):
    """Limits /auth/* per IP address, all four endpoints together."""

    scope = "auth"
