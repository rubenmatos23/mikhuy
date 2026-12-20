import logging
import time

from accounts.time_zones import is_valid_time_zone


class TimeZoneMiddleware:
    """Reads X-Time-Zone into `request.client_time_zone`; None when missing or invalid.

    The token is only checked later, inside the API view, so `PlayerView` stores the value.
    """

    def __init__(self, get_response):
        self.get_response = get_response

    def __call__(self, request):
        name = request.headers.get("X-Time-Zone", "")
        request.client_time_zone = name if is_valid_time_zone(name) else None
        return self.get_response(request)


request_log = logging.getLogger("mikhuy.requests")


class RequestLogMiddleware:
    """One INFO line per API request: method, path, status, duration and the player's public id.

    Never logs headers, so the token stays out of the logs. DRF sets `request.user` on the Django
    request when it authenticates, so the player is known once the view has run.
    """

    def __init__(self, get_response):
        self.get_response = get_response

    def __call__(self, request):
        if not request.path.startswith("/api/v1/"):
            return self.get_response(request)
        started = time.monotonic()
        response = self.get_response(request)
        user = getattr(request, "user", None)
        player = getattr(user, "public_id", None) if user and user.is_authenticated else None
        request_log.info(
            "%s %s %s %dms player=%s",
            request.method,
            request.path,
            response.status_code,
            round((time.monotonic() - started) * 1000),
            player or "-",
        )
        return response
