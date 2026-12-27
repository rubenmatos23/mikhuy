import json

from django import forms
from django.conf import settings
from django.contrib import admin
from django.db import models
from django.utils.html import format_html

from content.images import file_url
from content.models import (
    Continent,
    Country,
    Dish,
    Ingredient,
    Pack,
    ReferencePhoto,
    Step,
    StepIngredient,
    Tool,
)
from content.widgets import PhotoField, PhotoWidget

PHOTO_UPLOADS = {models.ImageField: {"form_class": PhotoField, "widget": PhotoWidget}}

admin.site.register([Continent, Pack])


class DishInlineForm(forms.ModelForm):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, **kwargs)
        if not self.instance._state.adding:  # The id is the primary key: set once.
            self.fields["id"].widget.attrs["readonly"] = True


class DishInline(admin.TabularInline):
    model = Dish
    form = DishInlineForm
    fields = ["order", "id", "name", "difficulty", "minutes", "published"]
    extra = 0
    show_change_link = True


@admin.register(Country)
class CountryAdmin(admin.ModelAdmin):
    list_display = ["code", "name", "continent", "published", "published_dishes", "in_app"]
    list_filter = ["continent", "published"]
    search_fields = ["code", "name"]
    inlines = [DishInline]

    def get_queryset(self, request):
        return super().get_queryset(request).with_published_dishes()

    @admin.display(description="published dishes")
    def published_dishes(self, country):
        return country.published_dishes

    @admin.display(boolean=True, description="in the app")
    def in_app(self, country):
        """A country needs exactly 5 published dishes to appear in the app."""
        return country.published and country.published_dishes == settings.DISHES_PER_COUNTRY


class IngredientInline(admin.TabularInline):
    model = Ingredient
    extra = 0


class ToolInline(admin.TabularInline):
    model = Tool
    extra = 0


class StepInline(admin.StackedInline):
    model = Step
    formfield_overrides = PHOTO_UPLOADS
    extra = 0
    show_change_link = True  # The step's own page has its ingredients.
    verbose_name_plural = "steps (press Change on a step to edit its ingredients)"


class StepIngredientInline(admin.TabularInline):
    model = StepIngredient
    extra = 0

    def get_formset(self, request, obj=None, **kwargs):
        self.step = obj
        return super().get_formset(request, obj, **kwargs)

    def formfield_for_foreignkey(self, db_field, request, **kwargs):
        if db_field.name == "ingredient":  # Only those of this dish.
            dish = self.step.dish_id if self.step else None
            kwargs["queryset"] = Ingredient.objects.filter(dish=dish)
        return super().formfield_for_foreignkey(db_field, request, **kwargs)


@admin.register(Step)
class StepAdmin(admin.ModelAdmin):
    list_display = ["__str__", "text"]
    list_filter = ["dish"]
    search_fields = ["dish__id", "text"]
    inlines = [StepIngredientInline]
    formfield_overrides = PHOTO_UPLOADS

    def get_readonly_fields(self, request, obj=None):
        return ["dish"] if obj else []  # The ingredients belong to the dish.

    def get_inlines(self, request, obj):
        return self.inlines if obj else []  # A new step has no dish to choose them from yet.


class ReferencePhotoInline(admin.TabularInline):
    model = ReferencePhoto
    formfield_overrides = PHOTO_UPLOADS
    extra = 0


class HasPhotoFilter(admin.SimpleListFilter):
    title = "has photo"
    parameter_name = "has_photo"

    def lookups(self, request, model_admin):
        return [("yes", "Yes"), ("no", "No")]

    def queryset(self, request, queryset):
        if self.value() == "yes":
            return queryset.exclude(image="")
        return queryset.filter(image="") if self.value() == "no" else queryset


@admin.register(Dish)
class DishAdmin(admin.ModelAdmin):
    list_display = ["id", "name", "country", "order", "difficulty", "has_photo", "published"]
    list_editable = ["order", "published"]
    list_filter = ["published", HasPhotoFilter, "country"]
    search_fields = ["id", "name", "local_name"]
    readonly_fields = ["steps_json"]
    inlines = [IngredientInline, ToolInline, StepInline, ReferencePhotoInline]
    formfield_overrides = PHOTO_UPLOADS

    def get_readonly_fields(self, request, obj=None):
        # Changing a primary key would create a second dish.
        return [*self.readonly_fields, "id"] if obj else self.readonly_fields

    @admin.display(boolean=True, description="has photo", ordering="image")
    def has_photo(self, dish):
        return bool(dish.image)

    @admin.display(description="steps JSON (as last saved)")
    def steps_json(self, dish):
        if not dish.pk:
            return "-"
        steps = [
            {
                "text": step.text,
                "ingredients": [row.ingredient.key for row in step.step_ingredients.all()],
                "tip": step.tip or None,
                "image": file_url(step.image),
                "video": file_url(step.video),
            }
            for step in dish.steps.prefetch_related("step_ingredients__ingredient")
        ]
        payload = {
            "dishId": dish.pk,
            "tools": [tool.name for tool in dish.tools.all()],
            "serve": dish.serve,
            "steps": steps,
        }
        return format_html("<pre>{}</pre>", json.dumps(payload, indent=2, ensure_ascii=False))
