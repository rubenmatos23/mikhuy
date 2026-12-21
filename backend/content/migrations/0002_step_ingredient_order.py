import django.db.models.deletion
from django.db import migrations, models


def number_ingredients(apps, schema_editor):
    """Until now a step showed its ingredients in the order of the dish: start from that."""
    StepIngredient = apps.get_model("content", "StepIngredient")
    step, position = None, 0
    for row in StepIngredient.objects.order_by("step", "ingredient__order", "ingredient"):
        position = position + 1 if row.step_id == step else 1
        step, row.order = row.step_id, position
        row.save(update_fields=["order"])


class Migration(migrations.Migration):
    dependencies = [("content", "0001_initial")]

    operations = [
        # The table exists already, made by the many-to-many field. Only Django's idea of it changes.
        migrations.SeparateDatabaseAndState(
            state_operations=[
                migrations.CreateModel(
                    name="StepIngredient",
                    fields=[
                        (
                            "id",
                            models.BigAutoField(
                                auto_created=True,
                                primary_key=True,
                                serialize=False,
                                verbose_name="ID",
                            ),
                        ),
                        (
                            "ingredient",
                            models.ForeignKey(
                                on_delete=django.db.models.deletion.CASCADE,
                                related_name="step_ingredients",
                                to="content.ingredient",
                            ),
                        ),
                        (
                            "step",
                            models.ForeignKey(
                                on_delete=django.db.models.deletion.CASCADE,
                                related_name="step_ingredients",
                                to="content.step",
                            ),
                        ),
                    ],
                    options={
                        "db_table": "content_step_ingredients",
                        "unique_together": {("step", "ingredient")},
                    },
                ),
                migrations.AlterField(
                    model_name="step",
                    name="ingredients",
                    field=models.ManyToManyField(
                        blank=True,
                        related_name="steps",
                        through="content.StepIngredient",
                        to="content.ingredient",
                    ),
                ),
            ],
        ),
        migrations.AddField(
            model_name="stepingredient",
            name="order",
            field=models.PositiveSmallIntegerField(default=0),
        ),
        migrations.AlterModelOptions(name="stepingredient", options={"ordering": ["order", "id"]}),
        migrations.RunPython(number_ingredients, migrations.RunPython.noop),
    ]
