from datetime import date, timedelta


def week_start(day: date) -> date:
    """The Sunday on or before the day."""
    return day - timedelta(days=day.isoweekday() % 7)
