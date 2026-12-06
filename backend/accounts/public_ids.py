"""Public ids such as u_0001 and att_0042: numbered on their own, not from primary keys."""

from django.db import models, transaction


class PublicIdCounter(models.Model):
    """Last number given out per prefix."""

    prefix = models.CharField(max_length=10, primary_key=True)
    last_value = models.PositiveBigIntegerField(default=0)

    class Meta:
        app_label = "accounts"

    def __str__(self):
        return f"{self.prefix}_{self.last_value:04d}"


class PublicIdModel(models.Model):
    """Gives the object its public id the first time it is saved."""

    PUBLIC_ID_PREFIX: str

    public_id = models.CharField(max_length=32, unique=True, editable=False)

    class Meta:
        abstract = True

    def save(self, *args, **kwargs):
        with transaction.atomic():
            if not self.public_id:
                self.public_id = next_public_id(self.PUBLIC_ID_PREFIX)
            super().save(*args, **kwargs)


@transaction.atomic
def next_public_id(prefix: str) -> str:
    PublicIdCounter.objects.get_or_create(prefix=prefix)
    # The update locks the row until commit, so two requests never read the same value.
    PublicIdCounter.objects.filter(prefix=prefix).update(last_value=models.F("last_value") + 1)
    return str(PublicIdCounter.objects.get(prefix=prefix))
