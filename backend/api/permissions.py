from django.conf import settings
from rest_framework.permissions import BasePermission


class CanReadDocs(BasePermission):
    """API docs: everyone when DOCS_PUBLIC is on, otherwise staff signed in to the admin."""

    def has_permission(self, request, view):
        return settings.DOCS_PUBLIC or bool(request.user and request.user.is_staff)
