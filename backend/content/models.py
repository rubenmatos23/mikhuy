from django.conf import settings
from django.db import models
from django.db.models import Count, Q

from content.images import content_image_path, content_storage


class Pack(models.Model):
    id = models.SlugField(primary_key=True)
    name = models.CharField(max_length=100)
    free = models.BooleanField(default=True)

    def __str__(self):
        return self.name


class Continent(models.Model):
    id = models.SlugField(primary_key=True)
    name = models.CharField(max_length=50)
    order = models.PositiveSmallIntegerField(default=0)

    class Meta:
        ordering = ["order"]

    def __str__(self):
        return self.name


class CountryQuerySet(models.QuerySet):
    def with_published_dishes(self):
        return self.annotate(
            published_dishes=Count("dishes", filter=Q(dishes__published=True), distinct=True)
        )

    def playable(self):
        """Countries the app may show: published, with a full set of published dishes."""
        return self.with_published_dishes().filter(
            published=True, published_dishes=settings.DISHES_PER_COUNTRY
        )


class Country(models.Model):
    code = models.CharField(max_length=3, primary_key=True, help_text="ISO 3166-1 alpha-3")
    name = models.CharField(max_length=100)
    continent = models.ForeignKey(Continent, on_delete=models.PROTECT, related_name="countries")
    pack = models.ForeignKey(
        Pack, null=True, blank=True, on_delete=models.PROTECT, related_name="countries"
    )
    published = models.BooleanField(default=False)

    objects = CountryQuerySet.as_manager()

    class Meta:
        ordering = ["name"]
        verbose_name_plural = "countries"

    def __str__(self):
        return self.name


class DishQuerySet(models.QuerySet):
    def available(self):
        """Dishes the app may show: published, in a published country."""
        return self.filter(published=True, country__published=True)


class Dish(models.Model):
    class Difficulty(models.TextChoices):
        EASY = "Easy"
        MEDIUM = "Medium"
        HARD = "Hard"

    id = models.SlugField(primary_key=True, help_text="For example per-ceviche.")
    country = models.ForeignKey(Country, on_delete=models.CASCADE, related_name="dishes")
    order = models.PositiveSmallIntegerField(default=0)
    name = models.CharField(max_length=100)
    local_name = models.CharField(max_length=100, blank=True)
    difficulty = models.CharField(max_length=10, choices=Difficulty, default=Difficulty.EASY)
    minutes = models.PositiveSmallIntegerField(default=30)
    servings = models.PositiveSmallIntegerField(default=4)
    image = models.ImageField(
        storage=content_storage, upload_to=content_image_path, blank=True, max_length=500
    )
    about = models.TextField(blank=True)
    history = models.TextField(blank=True)
    serve = models.TextField(blank=True, help_text="Shown at the end, before taking the photo.")
    diet_tags = models.JSONField(default=list, blank=True)
    pack = models.ForeignKey(
        Pack, null=True, blank=True, on_delete=models.PROTECT, related_name="dishes"
    )
    version = models.PositiveIntegerField(default=1)
    published = models.BooleanField(default=False)

    objects = DishQuerySet.as_manager()

    image_name = "dish"  # In the file name of the photo.

    class Meta:
        ordering = ["country", "order", "id"]
        verbose_name_plural = "dishes"

    def __str__(self):
        return self.name


class Ingredient(models.Model):
    dish = models.ForeignKey(Dish, on_delete=models.CASCADE, related_name="ingredients")
    key = models.SlugField(help_text="Id within the dish. Do not change it later.")
    order = models.PositiveSmallIntegerField(default=0)
    name = models.CharField(max_length=200)
    amount = models.DecimalField(max_digits=8, decimal_places=3, null=True, blank=True)
    unit = models.CharField(max_length=20, blank=True)
    label = models.CharField(
        max_length=50, blank=True, help_text='Instead of an amount, for example "To taste".'
    )
    substitute = models.CharField(max_length=200, blank=True)

    class Meta:
        ordering = ["order", "id"]
        constraints = [
            models.UniqueConstraint(fields=["dish", "key"], name="unique_ingredient_key")
        ]

    def __str__(self):
        return self.name


class Tool(models.Model):
    dish = models.ForeignKey(Dish, on_delete=models.CASCADE, related_name="tools")
    order = models.PositiveSmallIntegerField(default=0)
    name = models.CharField(max_length=200)

    class Meta:
        ordering = ["order", "id"]

    def __str__(self):
        return self.name


class Step(models.Model):
    dish = models.ForeignKey(Dish, on_delete=models.CASCADE, related_name="steps")
    order = models.PositiveSmallIntegerField(default=0)
    text = models.TextField()
    tip = models.TextField(blank=True)
    image = models.ImageField(
        storage=content_storage, upload_to=content_image_path, blank=True, max_length=500
    )
    video = models.FileField(upload_to="steps/", blank=True, max_length=500)
    ingredients = models.ManyToManyField(
        Ingredient, through="StepIngredient", blank=True, related_name="steps"
    )

    class Meta:
        ordering = ["order", "id"]

    def __str__(self):
        return f"{self.dish_id} step {self.order}"

    @property
    def image_name(self):
        return f"step-{self.order}"


class StepIngredient(models.Model):
    """An ingredient used in a step. The order is the step's own, not that of the dish."""

    step = models.ForeignKey(Step, on_delete=models.CASCADE, related_name="step_ingredients")
    ingredient = models.ForeignKey(
        Ingredient, on_delete=models.CASCADE, related_name="step_ingredients"
    )
    order = models.PositiveSmallIntegerField(default=0)

    class Meta:
        db_table = "content_step_ingredients"  # Was the automatic table of Step.ingredients.
        ordering = ["order", "id"]
        unique_together = [("step", "ingredient")]

    def __str__(self):
        return f"{self.step}: {self.ingredient}"


class ReferencePhoto(models.Model):
    """What the dish should look like, for the AI, the reviewers and recipe QA."""

    dish = models.ForeignKey(Dish, on_delete=models.CASCADE, related_name="reference_photos")
    image = models.ImageField(storage=content_storage, upload_to=content_image_path)

    image_name = "ref"

    def __str__(self):
        return f"Reference photo of {self.dish_id}"
