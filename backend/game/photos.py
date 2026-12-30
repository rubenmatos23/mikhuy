"""The players' photos: a copy to send to the AI, and a hash to recognise a photo again."""

from io import BytesIO

from PIL import Image

from content.images import upright_image

AI_MAX_SIDE = 1280
AI_JPEG_QUALITY = 85
# Of 256 bits. Saving a photo again or resizing it changes a few; another photo changes many.
MAX_HASH_DISTANCE = 10


def ai_jpeg(data: bytes) -> bytes:
    """Upright, at most 1280 px, and without metadata such as the place where it was taken."""
    image = upright_image(BytesIO(data), AI_MAX_SIDE)
    image.info = {}
    buffer = BytesIO()
    image.save(buffer, "JPEG", quality=AI_JPEG_QUALITY)
    return buffer.getvalue()


def perceptual_hash(data: bytes) -> str:
    """64 hex digits: for each cell of a 16 x 16 grid, is it brighter than the next one?

    Raises `ValidationError` when the photo cannot be decoded.
    """
    image = upright_image(BytesIO(data), AI_MAX_SIDE)
    pixels = image.convert("L").resize((17, 16), Image.Resampling.LANCZOS).tobytes()
    bits = 0
    for row in range(16):
        for column in range(16):
            left = row * 17 + column
            bits = bits << 1 | (pixels[left] > pixels[left + 1])
    return f"{bits:064x}"
