"""Recipe photos and players' photos: processing, storages, admin, API and commands."""

import runpy
from io import BytesIO
from pathlib import Path
from types import SimpleNamespace

import pytest
from django.conf import settings as django_settings
from django.contrib.admin.widgets import AdminFileWidget
from django.core.exceptions import ValidationError
from django.core.files.base import ContentFile
from django.core.files.uploadedfile import SimpleUploadedFile
from django.core.management import CommandError, call_command
from django.urls import reverse
from PIL import Image
from storages.backends.s3 import S3Storage

from accounts.models import Player
from content.images import content_storage, process_image
from content.management.commands import check_r2
from content.management.commands.import_content import import_dish, read
from content.models import Dish, Pack, ReferencePhoto
from tests.factories import AttemptFactory, PlayerFactory, country_with_dishes

R2 = {
    "R2_ACCESS_KEY_ID": "the-key-id",
    "R2_SECRET_ACCESS_KEY": "the-secret",
    "R2_ENDPOINT_URL": "https://account.r2.example.com",
    "R2_CONTENT_BUCKET": "content-bucket",
    "R2_CONTENT_PUBLIC_URL": "https://img.example.com/",
    "R2_ATTEMPTS_BUCKET": "attempts-bucket",
}


def picture(size=(40, 20), color="red", image_format="JPEG", name="My Photo.jpg", **options):
    buffer = BytesIO()
    Image.new("RGB", size, color).save(buffer, image_format, **options)
    return SimpleUploadedFile(name, buffer.getvalue())


@pytest.fixture
def dish(db):
    return country_with_dishes(code="PER").dishes.first()


@pytest.fixture
def staff(client, db):
    client.force_login(Player.objects.create_superuser("staff", password="staff-password"))
    return client


# Settings


def storages_with(monkeypatch, **variables):
    monkeypatch.setenv("SENTRY_DSN", "")
    for name in R2:
        monkeypatch.setenv(name, variables.get(name, ""))
    path = Path(django_settings.BASE_DIR) / "mikhuy" / "settings.py"
    return runpy.run_path(str(path))["STORAGES"]


def test_r2_storages_when_configured(monkeypatch):
    options = storages_with(monkeypatch, **R2)
    assert options.keys() == {"default", "staticfiles", "content", "attempts"}
    content, attempts = (
        S3Storage(**options[alias]["OPTIONS"]) for alias in ("content", "attempts")
    )

    assert content.url("content/PER/a.webp") == "https://img.example.com/content/PER/a.webp"
    assert content._get_write_parameters("a.webp") == {
        "CacheControl": "public, max-age=31536000, immutable",
        "ContentType": "image/webp",
    }
    signed = attempts.url("attempts/u/a.jpg")  # Signing needs no network.
    assert signed.startswith("https://") and "attempts-bucket" in signed
    assert "X-Amz-Expires=3600" in signed and "X-Amz-Signature=" in signed


def test_local_folders_without_r2(monkeypatch):
    options = storages_with(monkeypatch)
    locations = {options[alias]["OPTIONS"]["location"] for alias in ("content", "attempts")}
    assert locations == {
        Path(django_settings.BASE_DIR) / "media" / a for a in ("content", "attempts")
    }


# Processing


def test_photo_becomes_an_upright_small_webp_without_metadata():
    exif = Image.Exif()
    exif[0x0112] = 6  # Rotate 90 degrees clockwise to show it.
    exif[0x010F] = "Phone maker"
    result = process_image(picture((2400, 1200), exif=exif, xmp=b"<x:xmpmeta>place</x:xmpmeta>"))

    image = Image.open(result)
    assert (image.format, image.mode, image.size) == ("WEBP", "RGB", (800, 1600))
    assert not image.getexif() and "exif" not in image.info and "xmp" not in image.info
    assert b"place" not in result.open().read()


def test_small_and_transparent_photos_are_not_enlarged():
    buffer = BytesIO()
    Image.new("RGBA", (30, 10), (255, 0, 0, 255)).save(buffer, "PNG")
    image = Image.open(process_image(SimpleUploadedFile("a.png", buffer.getvalue())))
    assert (image.mode, image.size) == ("RGB", (30, 10))


def test_the_name_follows_the_content():
    first, same, other = (process_image(picture(color=c)).name for c in ("red", "red", "blue"))
    assert first == same != other


def test_unusable_files_are_refused(settings):
    whole = picture((400, 400)).read()
    for data in (b"not an image", b"", whole[: len(whole) // 2]):
        with pytest.raises(ValidationError, match="not an image"):
            process_image(SimpleUploadedFile("a.jpg", data))
    settings.MAX_CONTENT_IMAGE_BYTES = 1024 * 1024
    with pytest.raises(ValidationError, match=r"is 2\.0 MB\. The limit is 1 MB"):
        process_image(SimpleUploadedFile("a.jpg", b"x" * 2 * 1024 * 1024))


# Admin


def form_data(page):
    forms = [page.context["adminform"].form]
    for inline in page.context["inline_admin_formsets"]:
        forms += [inline.formset.management_form, *inline.formset.forms]
    return {
        bound.html_name: bound.value()
        for form in forms
        for bound in form
        if not isinstance(bound.field.widget, AdminFileWidget)
        and (bound.value() or bound.value() == 0 and bound.value() is not False)
    }


def test_admin_uploads_photos_of_dish_step_and_reference(staff, dish):
    dish.steps.create(order=1, text="Cook.")
    url = reverse("admin:content_dish_change", args=[dish.pk])
    data = form_data(staff.get(url))
    data |= {
        "image": picture(color="red"),
        "steps-0-image": picture(color="green"),
        "reference_photos-TOTAL_FORMS": 1,
        "reference_photos-0-dish": dish.pk,
        "reference_photos-0-image": picture(color="blue"),
    }
    response = staff.post(url, data)
    assert response.status_code == 302, response.context["errors"]

    dish.refresh_from_db()
    files = [dish.image, dish.steps.get().image, dish.reference_photos.get().image]
    for file, name in zip(files, ["dish", "step-1", "ref"], strict=True):
        assert file.name.startswith(f"content/PER/{dish.pk}/{name}-")
        assert file.name.endswith(".webp") and file.storage.exists(file.name)
    page = staff.get(url).content.decode()
    assert all(f'<img src="{file.url}"' in page for file in files)

    # Saving again without a new file changes nothing.
    assert staff.post(url, form_data(staff.get(url))).status_code == 302
    before = dish.image.name
    dish.refresh_from_db()
    assert dish.image.name == before


@pytest.mark.parametrize(
    ("content", "message"),
    [(b"not an image", "not an image that can be read"), (b"x" * 3000, "The limit is 0 MB")],
)
def test_admin_explains_a_refused_file(staff, dish, settings, content, message):
    settings.MAX_CONTENT_IMAGE_BYTES = 2000
    url = reverse("admin:content_dish_change", args=[dish.pk])
    data = form_data(staff.get(url)) | {"image": SimpleUploadedFile("a.jpg", content)}
    response = staff.post(url, data)
    assert response.status_code == 200
    assert message in response.content.decode()
    dish.refresh_from_db()
    assert not dish.image


def test_dish_list_filters_by_photo(staff, dish):
    dish.image = process_image(picture())
    dish.save()
    url = reverse("admin:content_dish_changelist")

    def listed(**query):
        return set(staff.get(url, query).context["cl"].queryset)

    others = set(Dish.objects.exclude(pk=dish.pk))
    assert listed(has_photo="yes") == {dish}
    assert listed(has_photo="no") == others
    assert listed() == {dish, *others}


# API


def test_passport_has_the_photo_of_the_best_attempt(api, player, dish, make_photo):
    best = AttemptFactory(player=player, dish=dish, ai_score=90, photo=make_photo())
    AttemptFactory(player=player, dish=dish, ai_score=60, photo=make_photo())
    dishes = api.get("/api/v1/passport/countries/PER").json()["dishes"]
    urls = {row["dishId"]: row["photoUrl"] for row in dishes}
    assert urls.pop(dish.pk) == f"http://testserver{best.photo.url}"
    assert set(urls.values()) == {None}


def test_passport_uses_the_signed_url(api, player, dish, make_photo, monkeypatch):
    attempt = AttemptFactory(player=player, dish=dish, photo=make_photo())
    signed = "https://account.example.com/a.jpg?X-Amz-Signature=1&X-Amz-Expires=3600"
    monkeypatch.setattr(attempt.photo.storage, "url", lambda name: signed)
    dishes = api.get("/api/v1/passport/countries/PER").json()["dishes"]
    assert dishes[0]["photoUrl"] == signed


def test_import_content_keeps_uploads_over_urls(imported, settings):
    dish = Dish.objects.get(pk="ita-carbonara")
    folder = settings.CONTENT_DIR / "ITA"
    recipe = read(folder / "recipes.json")["dishes"][0]
    guide = read(folder / "steps" / "ita-carbonara.json")
    recipe["image"] = guide["steps"][0]["image"] = "https://cdn.example.com/a.jpg"

    def run():
        import_dish(dish.country, Pack.objects.get(), 1, recipe, guide)
        dish.refresh_from_db()
        return dish.image.name, dish.steps.first().image.name

    assert run() == ("https://cdn.example.com/a.jpg",) * 2
    step = dish.steps.first()
    dish.image, step.image = process_image(picture()), process_image(picture())
    dish.save()
    step.save()
    assert run() == (dish.image.name, step.image.name)
    assert dish.image.name.startswith("content/ITA/ita-carbonara/dish-")


# Commands


@pytest.fixture
def folder(tmp_path, dish):
    dish.steps.create(order=1, text="Cook.")
    folder = tmp_path / "photos"
    folder.mkdir()
    for name, color in [
        (f"{dish.pk}.jpg", "red"),
        (f"{dish.pk}-step-1.png", "green"),
        (f"{dish.pk}-ref-1.webp", "blue"),
        (f"{dish.pk}-ref-2.jpg", "white"),
    ]:
        write(folder / name, color)
    return folder


def write(path, color):
    image_format = {".jpg": "JPEG", ".png": "PNG", ".webp": "WEBP"}[path.suffix]
    path.write_bytes(picture(color=color, image_format=image_format).read())


def names(dish):
    dish.refresh_from_db()
    photos = [dish.image, *(s.image for s in dish.steps.all())]
    photos += [r.image for r in dish.reference_photos.order_by("pk")]
    return [photo.name for photo in photos]


def test_import_images(folder, dish, capsys):
    call_command("import_images", folder, dry_run=True)
    assert "Would upload 4, unchanged 0." in capsys.readouterr().out
    assert names(dish) == ["", ""] and not ReferencePhoto.objects.exists()

    call_command("import_images", folder)
    assert "Uploaded 4, unchanged 0." in capsys.readouterr().out
    first = names(dish)
    assert len(first) == 4 and all(first)

    call_command("import_images", folder)
    assert "Uploaded 0, unchanged 4." in capsys.readouterr().out
    assert names(dish) == first

    write(folder / f"{dish.pk}-ref-1.webp", "black")
    call_command("import_images", folder)
    assert "Uploaded 1, unchanged 3." in capsys.readouterr().out
    second = names(dish)
    assert [a == b for a, b in zip(first, second, strict=True)] == [True, True, False, True]

    # A lost file, for example after moving to R2, is uploaded again.
    content_storage().delete(dish.image.name)
    call_command("import_images", folder)
    assert "Uploaded 1, unchanged 3." in capsys.readouterr().out
    assert content_storage().exists(names(dish)[0])


def test_import_images_lists_what_it_cannot_use(folder, dish, capsys):
    for name in ["nope.jpg", f"{dish.pk}-step-9.jpg", f"{dish.pk}-ref-9.jpg", f"{dish.pk}.png"]:
        write(folder / name, "red")
    (folder / "notes.txt").write_text("hello")
    (folder / f"{dish.pk}-ref-3.jpg").write_bytes(b"broken")

    with pytest.raises(CommandError, match="2 files"):
        call_command("import_images", folder)
    out = capsys.readouterr().out
    unmatched, failed = out.split("No dish or step:")[1].split("Not uploaded:")
    for name in ["nope.jpg", "-step-9.jpg", "-ref-9.jpg", "notes.txt"]:
        assert name in unmatched
    assert f"{dish.pk}.png: same photo as {dish.pk}.jpg" in failed
    assert "-ref-3.jpg: This file is not an image" in failed
    assert "Uploaded 4" in out
    assert dish.reference_photos.count() == 2


def test_clean_images(folder, dish, capsys):
    storage = content_storage()
    call_command("clean_images")
    assert "0 of 0" in capsys.readouterr().out

    call_command("import_images", folder)
    old = names(dish)[0]
    write(folder / f"{dish.pk}.jpg", "black")
    call_command("import_images", folder)
    elsewhere = storage.save("check-r2/a.txt", ContentFile(b"x"))
    capsys.readouterr()

    call_command("clean_images")
    out = capsys.readouterr().out
    assert old in out and "1 of 5 images are unused" in out
    assert storage.exists(old)

    call_command("clean_images", delete=True)
    assert not storage.exists(old) and storage.exists(elsewhere)
    assert all(storage.exists(name) for name in names(dish))

    # A database that knows none of the files is probably the wrong one.
    Dish.objects.update(image="")
    dish.steps.update(image="")
    ReferencePhoto.objects.all().delete()
    with pytest.raises(CommandError, match="wrong database"):
        call_command("clean_images", delete=True)
    assert len(list((Path(storage.location) / "content").rglob("*.webp"))) == 4


@pytest.fixture
def web(monkeypatch, settings, media_root):
    """Local folders that answer over HTTP like the two buckets. Returns the unsigned status."""
    settings.R2_ENABLED = True
    state = SimpleNamespace(unsigned=400)
    storages = check_r2.storages
    signed = storages["attempts"]
    monkeypatch.setattr(signed, "url", lambda name: f"/attempts/{name}?X-Amz-Credential=the-key-id")
    settings.STORAGES["attempts"]["OPTIONS"]["access_key"] = "the-key-id"

    def get(url, timeout):
        path, _, query = url.partition("?")
        if path.startswith("/attempts/") and not query:
            return SimpleNamespace(status_code=state.unsigned, content=b"")
        path = path.removeprefix("/media")
        return SimpleNamespace(status_code=200, content=(media_root / path[1:]).read_bytes())

    monkeypatch.setattr(check_r2.requests, "get", get)
    return state


def test_check_r2(web, media_root, capsys):
    call_command("check_r2")
    out = capsys.readouterr().out
    assert "R2 works." in out and "refused unsigned (status 400)" in out
    assert "the-key-id" not in out and "X-Amz-Credential=***" in out
    assert not [path for path in media_root.rglob("*") if path.is_file()]


def test_check_r2_fails_when_attempts_are_public(web, media_root, capsys):
    web.unsigned = 200
    with pytest.raises(CommandError, match="attempts"):
        call_command("check_r2")
    assert "not refused unsigned (status 200)" in capsys.readouterr().out
    assert not [path for path in media_root.rglob("*") if path.is_file()]


def test_check_r2_needs_configuration():
    with pytest.raises(CommandError, match="not configured"):
        call_command("check_r2")


def test_deleting_a_player_deletes_photos_from_the_attempts_storage(
    dish, make_photo, django_capture_on_commit_callbacks
):
    player = PlayerFactory()
    photo = AttemptFactory(player=player, dish=dish, photo=make_photo()).photo
    assert photo.storage.exists(photo.name)
    with django_capture_on_commit_callbacks(execute=True):
        player.delete()
    assert not photo.storage.exists(photo.name)
