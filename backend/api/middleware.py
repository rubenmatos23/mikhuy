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
