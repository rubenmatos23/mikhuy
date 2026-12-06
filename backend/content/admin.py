import json

from django import forms
from django.conf import settings
from django.contrib import admin
from django.utils.html import format_html

from content.models import Continent, Country, Dish, Ingredient, Pack, ReferencePhoto, Step, Tool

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
    extra = 0

    def get_formset(self, request, obj=None, **kwargs):
        self.dish = obj
        return super().get_formset(request, obj, **kwargs)

    def formfield_for_manytomany(self, db_field, request, **kwargs):
        if db_field.name == "ingredients":  # Only those of this dish.
            kwargs["queryset"] = Ingredient.objects.filter(dish=self.dish)
        return super().formfield_for_manytomany(db_field, request, **kwargs)


class ReferencePhotoInline(admin.TabularInline):
    model = ReferencePhoto
    extra = 0


@admin.register(Dish)
class DishAdmin(admin.ModelAdmin):
    list_display = ["id", "name", "country", "order", "difficulty", "published"]
    list_editable = ["order", "published"]
    list_filter = ["published", "country"]
    search_fields = ["id", "name", "local_name"]
    readonly_fields = ["steps_json"]
    inlines = [IngredientInline, ToolInline, StepInline, ReferencePhotoInline]

    def get_readonly_fields(self, request, obj=None):
        # Changing a primary key would create a second dish.
        return [*self.readonly_fields, "id"] if obj else self.readonly_fields

    @admin.display(description="steps JSON (as last saved)")
    def steps_json(self, dish):
        if not dish.pk:
            return "-"
        steps = [
            {
                "text": step.text,
                "ingredients": [ingredient.key for ingredient in step.ingredients.all()],
                "tip": step.tip or None,
                "image": step.image.name or None,
                "video": step.video.name or None,
            }
            for step in dish.steps.prefetch_related("ingredients")
        ]
        payload = {
            "dishId": dish.pk,
            "tools": [tool.name for tool in dish.tools.all()],
            "serve": dish.serve,
            "steps": steps,
        }
        return format_html("<pre>{}</pre>", json.dumps(payload, indent=2, ensure_ascii=False))
