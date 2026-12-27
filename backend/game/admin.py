import mimetypes

from django import forms
from django.contrib import admin, messages
from django.contrib.admin.helpers import ACTION_CHECKBOX_NAME
from django.core.exceptions import PermissionDenied
from django.db import transaction
from django.http import FileResponse, Http404
from django.shortcuts import get_object_or_404
from django.template.response import TemplateResponse
from django.urls import path, reverse
from django.utils.html import format_html, format_html_join

from game.models import Attempt, ManualReview
from game.services import ReviewAlreadyDecided, approve_review, delete_attempts, reject_review


@admin.register(Attempt)
class AttemptAdmin(admin.ModelAdmin):
    """Read-only, except for deleting. Simulated attempts have the AI model "simulated"."""

    list_display = [
        "public_id",
        "created_at",
        "player",
        "dish",
        "ai_score",
        "final_score",
        "ai_model",
        "has_photo",
    ]
    list_filter = ["ai_model"]
    list_select_related = ["player", "dish"]
    search_fields = ["public_id", "player__public_id"]
    fields = [
        "public_id",
        "player",
        "dish",
        "has_photo",
        "ai_score",
        "final_score",
        "breakdown",
        "compliment",
        "tip",
        "ai_model",
        "created_at",
        "local_date",
    ]
    readonly_fields = fields

    def has_add_permission(self, request):
        return False

    def has_change_permission(self, request, obj=None):
        return False

    @admin.display(description="photo", boolean=True)
    def has_photo(self, attempt):
        return bool(attempt.photo)

    def delete_model(self, request, obj):
        delete_attempts(Attempt.objects.filter(pk=obj.pk))

    def delete_queryset(self, request, queryset):
        delete_attempts(queryset)


class StatusFilter(admin.SimpleListFilter):
    """Shows the pending queue unless something else is chosen."""

    title = "status"
    parameter_name = "status"

    def lookups(self, request, model_admin):
        return [("approved", "Approved"), ("rejected", "Rejected"), ("all", "All")]

    def choices(self, changelist):
        default, *others = super().choices(changelist)
        return [{**default, "display": "Pending"}, *others]

    def queryset(self, request, queryset):
        status = self.value() or ManualReview.Status.PENDING
        return queryset if status == "all" else queryset.filter(status=status)


class ScoreForm(forms.Form):
    score = forms.IntegerField(min_value=0, max_value=100)

    def __init__(self, *args, review, **kwargs):
        super().__init__(*args, prefix=review.public_id, **kwargs)
        self.review = review


@admin.register(ManualReview)
class ManualReviewAdmin(admin.ModelAdmin):
    list_display = [
        "public_id",
        "requested_at",
        "dish",
        "photo",
        "reference",
        "ai_score",
        "breakdown",
        "status",
        "verdict_score",
    ]
    list_filter = [StatusFilter]
    list_select_related = ["attempt__dish"]
    ordering = ["requested_at"]
    search_fields = ["public_id", "attempt__public_id", "player__public_id"]
    actions = ["approve_with_score", "reject"]
    # Verdicts only go through the actions, which also update the player's progress.
    fields = [
        "public_id",
        "player",
        "attempt",
        "dish",
        "photo",
        "reference",
        "ai_score",
        "breakdown",
        "status",
        "verdict_score",
        "reviewer",
        "requested_at",
        "decided_at",
    ]
    readonly_fields = fields

    def has_add_permission(self, request):
        return False

    def get_queryset(self, request):
        return super().get_queryset(request).prefetch_related("attempt__dish__reference_photos")

    @admin.display(ordering="attempt__dish__name")
    def dish(self, review):
        return review.attempt.dish

    @admin.display(description="AI score", ordering="attempt__ai_score")
    def ai_score(self, review):
        return review.attempt.ai_score

    @admin.display
    def breakdown(self, review):
        return format_html_join("", "{}: {}<br>", review.attempt.breakdown.items())

    @admin.display
    def photo(self, review):
        return thumbnail(review, "photo") if review.attempt.photo else "-"

    @admin.display(description="reference photo")
    def reference(self, review):
        has_reference = bool(review.attempt.dish.reference_photos.all())
        return thumbnail(review, "reference") if has_reference else "-"

    # Photos are private, so they are served here to staff and not from a public media URL.

    def get_urls(self):
        return [
            path(
                "<int:pk>/<str:kind>.image",
                self.admin_site.admin_view(self.image_view),
                name="game_manualreview_image",
            ),
            *super().get_urls(),
        ]

    def image_view(self, request, pk, kind):
        review = get_object_or_404(ManualReview, pk=pk)
        if not self.has_view_permission(request, review):
            raise PermissionDenied
        if kind == "photo":
            image = review.attempt.photo
        elif kind == "reference":
            reference = review.attempt.dish.reference_photos.first()
            image = reference and reference.image
        else:
            image = None
        if not image:
            raise Http404
        try:
            file = image.open("rb")
        except FileNotFoundError:
            raise Http404 from None
        return FileResponse(file, content_type=mimetypes.guess_type(image.name)[0])

    @admin.action(description="Approve with score…", permissions=["change"])
    def approve_with_score(self, request, queryset):
        reviews = queryset.filter(status=ManualReview.Status.PENDING)
        data = request.POST if "apply" in request.POST else None
        score_forms = [ScoreForm(data, review=review) for review in reviews]
        if not score_forms:
            self.message_user(request, "No pending review selected.", messages.WARNING)
            return None

        if data and all([form.is_valid() for form in score_forms]):
            self._decide(
                request,
                [(approve_review, form.review, form.cleaned_data["score"]) for form in score_forms],
            )
            return None

        return TemplateResponse(
            request,
            "admin/game/approve_reviews.html",
            {
                **self.admin_site.each_context(request),
                "title": "Approve with score",
                "opts": self.opts,
                "rows": [
                    (form, self.photo(form.review), self.reference(form.review))
                    for form in score_forms
                ],
                "action_checkbox_name": ACTION_CHECKBOX_NAME,
            },
        )

    @admin.action(description="Reject", permissions=["change"])
    def reject(self, request, queryset):
        reviews = queryset.filter(status=ManualReview.Status.PENDING)
        if reviews:
            self._decide(request, [(reject_review, review) for review in reviews])
        else:
            self.message_user(request, "No pending review selected.", messages.WARNING)

    def _decide(self, request, decisions):
        """Each decision is (service function, review, *arguments). All succeed or none do."""
        try:
            with transaction.atomic():
                for decide, review, *arguments in decisions:
                    decide(review, request.user, *arguments)
        except ReviewAlreadyDecided:
            self.message_user(
                request, "Someone else just decided one of these. Nothing changed.", messages.ERROR
            )
        else:
            self.message_user(request, f"Reviews decided: {len(decisions)}.", messages.SUCCESS)


def thumbnail(review, kind):
    url = reverse("admin:game_manualreview_image", args=[review.pk, kind])
    return format_html(
        '<a href="{0}" target="_blank"><img src="{0}" alt="{1}" style="max-height:120px"></a>',
        url,
        kind,
    )
