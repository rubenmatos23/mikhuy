"""Photos of the recipes: processing, their place in the "content" storage, and their URLs."""

import hashlib
from io import BytesIO

from django.conf import settings
from django.core.exceptions import ValidationError
from django.core.files.base import ContentFile
from django.core.files.storage import storages
from PIL import Image, ImageOps

# Every processed photo is below this folder. `clean_images` looks nowhere else.
IMAGES_FOLDER = "content"
MAX_SIDE = 1600
WEBP_QUALITY = 80


def content_storage():
    """A callable, so that migrations name this function and not the storage's credentials."""
    return storages["content"]


def content_image_path(instance, filename):
    """content/<country code>/<dish id>/<name>-<content hash>.webp; see `process_image`."""
    dish = getattr(instance, "dish", instance)
    return f"{IMAGES_FOLDER}/{dish.country_id}/{dish.pk}/{instance.image_name}-{filename}"


def upright_image(file, max_side) -> Image.Image:
    """The photo as RGB, turned upright and at most `max_side` px. Keeps only its colour profile."""
    try:
        file.seek(0)
        image = Image.open(file)
        image.draft("RGB", (max_side, max_side))  # Large JPEGs are decoded smaller: less memory.
        image = ImageOps.exif_transpose(image).convert("RGB")
        image.thumbnail((max_side, max_side), Image.Resampling.LANCZOS)
    except (OSError, SyntaxError, ValueError, Image.DecompressionBombError) as error:
        raise ValidationError(
            "This file is not an image that can be read. Upload a JPEG, PNG or WebP photo."
        ) from error
    # EXIF and XMP can hold the place where it was taken.
    image.info = {k: v for k, v in image.info.items() if k == "icc_profile"}
    return image


def process_image(file) -> ContentFile:
    """The upload as an upright RGB WebP without metadata, named after a hash of its content.

    The name makes the URL change with the photo, so caches may keep each URL forever.
    """
    if file.size > settings.MAX_CONTENT_IMAGE_BYTES:
        limit = settings.MAX_CONTENT_IMAGE_BYTES // (1024 * 1024)
        raise ValidationError(
            f"The file is {file.size / (1024 * 1024):.1f} MB. The limit is {limit} MB."
        )
    buffer = BytesIO()
    upright_image(file, MAX_SIDE).save(buffer, "WEBP", quality=WEBP_QUALITY)
    data = buffer.getvalue()
    return ContentFile(data, name=f"{hashlib.sha256(data).hexdigest()[:12]}.webp")


def is_upload(file) -> bool:
    """False for an empty field, and for a URL that came from the content files."""
    return bool(file) and not file.name.startswith("https://")


def file_url(file) -> str | None:
    """The URL of an upload, or the URL itself when it came from the content files."""
    if not file:
        return None
    return file.url if is_upload(file) else file.name
