from django import forms
from django.contrib import admin
from django.contrib.auth.admin import UserAdmin

from accounts.models import Player, Preferences, SocialIdentity
from accounts.time_zones import is_valid_time_zone


class PlayerForm(UserAdmin.form):
    def clean_time_zone(self):
        name = self.cleaned_data["time_zone"]
        if not is_valid_time_zone(name):
            raise forms.ValidationError("Not an IANA time zone.")
        return name


class PreferencesInline(admin.StackedInline):
    model = Preferences


class SocialIdentityInline(admin.TabularInline):
    model = SocialIdentity
    extra = 0


@admin.register(Player)
class PlayerAdmin(UserAdmin):
    form = PlayerForm
    list_display = ["public_id", "username", "display_name", "email", "is_staff"]
    search_fields = ["public_id", "username", "display_name", "email"]
    readonly_fields = ["public_id"]
    raw_id_fields = ["home_country"]
    fieldsets = [
        *UserAdmin.fieldsets,
        (
            "Mikhuy",
            {
                "fields": [
                    "public_id",
                    "display_name",
                    "avatar_url",
                    "home_country",
                    "profile_visibility",
                    "plan",
                    "unlocked_packs",
                    "xp",
                    "level",
                    "time_zone",
                ]
            },
        ),
    ]

    def get_inlines(self, request, obj):
        return [PreferencesInline, SocialIdentityInline] if obj else []
