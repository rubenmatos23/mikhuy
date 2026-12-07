from functools import cache
from zoneinfo import available_timezones

_known_time_zones = cache(available_timezones)


def is_valid_time_zone(name: str) -> bool:
    return name in _known_time_zones()
