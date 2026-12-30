"""Errors with a code that the app can act on: {"version": 1, "error": "<code>"}."""

from drf_spectacular.utils import OpenApiExample, OpenApiResponse

from api.serializers import ErrorCodeSerializer


def error_body(code, **fields):
    return {"version": 1, "error": code, **fields}


def error_docs(description, code):
    return OpenApiResponse(
        ErrorCodeSerializer,
        description,
        [OpenApiExample(description, value=error_body(code))],
    )
