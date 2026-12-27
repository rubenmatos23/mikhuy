"""Export the content, edit it and import it again. Local storage only, see tests/settings.py."""

import json
import shutil
from io import BytesIO

import pytest
from django.apps import apps
from django.core.files.base import ContentFile
from django.core.management import CommandError, call_command
from PIL import Image

from content import recipe_files
from content.images import process_image
from content.management import common
from content.models import Continent, Country, Dish, Pack, ReferencePhoto, Step
from tests.factories import AttemptFactory, PlayerFactory

CARBONARA = "ITA/steps/ita-carbonara.json"


@pytest.fixture(autouse=True)
def nobody_is_asked(monkeypatch):
    def refuse(prompt):
        raise AssertionError(f"Asked: {prompt}")

    monkeypatch.setattr("builtins.input", refuse)


def snapshot(*app_labels):
    """Every row of every table, primary keys included."""
    return {
        model._meta.label: sorted(model.objects.values_list(), key=str)
        for label in app_labels or ("content", "game", "accounts")
        for model in apps.get_app_config(label).get_models()
    }


def photo(color, size=(40, 20)):
    buffer = BytesIO()
    Image.new("RGB", size, color).save(buffer, "PNG")
    return process_image(ContentFile(buffer.getvalue(), "a.png"))


def give_photo(row, color):
    row.image = photo(color)
    row.save()
    return row.image.name


@pytest.fixture
def edited(imported):
    """A database that staff worked on: every kind of value that the bundled files do not have."""
    Pack.objects.create(pk="extra", name="Extra", free=False)
    dish = Dish.objects.get(pk="ita-carbonara")
    dish.local_name, dish.diet_tags, dish.published = "Càrbonara", ["egg", "pork"], False
    dish.pack_id, dish.version, dish.order, dish.about = "extra", 3, 7, "Edited “here”.\nLine 2"
    dish.save()
    dish.ingredients.filter(key="guanciale").update(substitute="Pancetta", amount="0.125")
    dish.steps.filter(order=5).update(order=9)  # A gap.
    dish.tools.update(order=0)
    Country.objects.filter(pk="JPN").update(published=False, pack=None)
    give_photo(dish, "red")
    give_photo(dish.steps.all()[1], "green")
    Step.objects.filter(dish=dish, order=3).update(image="https://cdn.example.com/a.jpg")
    for color in ("blue", "white"):
        ReferencePhoto.objects.create(dish=dish, image=photo(color))
    AttemptFactory(player=PlayerFactory(), dish=dish)
    return dish


@pytest.fixture
def out(tmp_path):
    return tmp_path / "export"


def export(out, **options):
    call_command("export_content", out=out, **options)
    return out


def run_import(folder, **options):
    call_command("import_content", folder=folder, **options)


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def change(path, edit):
    content = read(path)
    edit(content)
    path.write_text(json.dumps(content), encoding="utf-8")


# Export


def test_export_equals_the_bundled_files(imported, out, settings):
    export(out)

    def without(item, model):
        return {k: v for k, v in item.items() if k not in recipe_files.extras(model)}

    assert (
        (out / "countries.json")
        .read_text(encoding="utf-8")
        .startswith('{\n  "countries": [\n    { "code": "PER", "name": "Peru", "continent": ')
    )
    bundled = read(settings.CONTENT_DIR / "countries.json")["countries"]
    exported = read(out / "countries.json")["countries"]
    assert sorted((without(c, Country) for c in exported), key=str) == sorted(bundled, key=str)
    files = {p.relative_to(out).as_posix() for p in out.rglob("*.json")}
    assert files == {
        p.relative_to(settings.CONTENT_DIR).as_posix() for p in settings.CONTENT_DIR.rglob("*.json")
    }
    for name in files - {"countries.json"}:
        if "/steps/" in name:  # Nothing extra: the same text, byte for byte.
            assert (out / name).read_bytes() == (settings.CONTENT_DIR / name).read_bytes()
            continue
        content = read(out / name)
        content["dishes"] = [without(dish, Dish) for dish in content["dishes"]]
        for dish in content["dishes"]:
            dish["ingredients"] = [
                without(i, apps.get_model("content", "Ingredient")) for i in dish["ingredients"]
            ]
        expected = (settings.CONTENT_DIR / name).read_text(encoding="utf-8")
        assert recipe_files.json_text(content) + "\n" == expected


def test_export_lists_unpublished_and_keeps_accents(edited, out, capsys):
    export(out)
    printed = capsys.readouterr().out
    assert printed.startswith("Database host: localhost")
    assert "country JPN" in printed and "dish ita-carbonara" in printed
    text = (out / "ITA/recipes.json").read_text(encoding="utf-8")
    assert "Càrbonara" in text and "“here”" in text and "Lasagne" in text
    dish = read(out / "ITA/recipes.json")["dishes"][-1]
    assert (dish["published"], dish["localName"], dish["image"]) == (False, "Càrbonara", None)
    assert read(out / CARBONARA)["steps"][2]["image"] == "https://cdn.example.com/a.jpg"


def test_export_does_not_write_over_files(imported, out):
    export(out, dish="ita-carbonara")
    before = (out / "ITA/recipes.json").read_bytes()
    with pytest.raises(CommandError, match="Use a new folder"):
        export(out)
    assert (out / "ITA/recipes.json").read_bytes() == before


def test_every_field_is_in_the_files():
    """The files have no place for new fields of these two models: extend the format then."""
    for name, fields in {
        "Tool": {"id", "dish", "order", "name"},
        "StepIngredient": {"id", "step", "ingredient", "order"},
    }.items():
        model = apps.get_model("content", name)
        assert {field.name for field in model._meta.concrete_fields} == fields


# Round trip


def test_export_then_overwrite_changes_nothing(edited, out, capsys):
    before = snapshot()
    export(out)
    run_import(out, overwrite=True)
    assert "0 added, 0 changed." in capsys.readouterr().out
    assert snapshot() == before


def test_an_export_restores_a_deleted_dish_and_country(edited, out):
    export(out)
    wanted = {model: list(model.objects.order_by("pk").values()) for model in (Country, Dish)}
    for row in wanted[Dish]:
        row["image"] = ""  # Photos travel with export_images.
    edited.attempts.all().delete()
    Country.objects.all().delete()
    run_import(out)
    assert {
        model: list(model.objects.order_by("pk").values()) for model in (Country, Dish)
    } == wanted
    assert edited.steps.count() == 5 and Step.objects.count() == 146


# Import


def test_default_import_only_adds(edited, out, capsys):
    export(out)
    change(out / "ITA/recipes.json", lambda c: [d.update(name="New") for d in c["dishes"]])
    change(out / "countries.json", lambda c: [x.update(name="New") for x in c["countries"]])
    Continent.objects.filter(pk="europe").update(name="Old world")
    Dish.objects.filter(pk="ita-lasagne").delete()
    before = snapshot()
    run_import(out)
    assert "1 added, 0 changed." in capsys.readouterr().out
    assert Dish.objects.get(pk="ita-lasagne").name == "New"
    assert Dish.objects.get(pk="ita-lasagne").steps.exists()
    Dish.objects.filter(pk="ita-lasagne").delete()
    assert snapshot() == before

    call_command("import_content")  # The bundled files, by default.
    Dish.objects.filter(pk="ita-lasagne").delete()
    assert snapshot() == before


def test_overwrite_updates_and_lists_what_it_removes(edited, out, capsys):
    export(out)

    def edit_dish(content):
        dish = content["dishes"][-1]
        dish.update(name="Carbonara", published=True)
        dish["ingredients"] = [i for i in dish["ingredients"] if i["id"] != "whole-egg"]

    def edit_steps(content):
        del content["steps"][0]  # The photo is on the second one.
        content["steps"][1]["ingredients"].remove("whole-egg")
        content["steps"].append({"text": "Eat.", "ingredients": ["spaghetti"]})

    change(out / "ITA/recipes.json", edit_dish)
    change(out / CARBONARA, edit_steps)
    before = snapshot()

    run_import(out, overwrite=True, dry_run=True)
    planned = capsys.readouterr().out
    assert snapshot() == before
    assert "REMOVE ingredient whole-egg" in planned
    assert "REMOVE step 1 (Bring a large pot of salted water to a boil.)" in planned
    assert "Dry run, nothing was saved: 0 added, 1 changed." in planned

    with_photo = edited.steps.exclude(image="").first()
    run_import(out, overwrite=True)
    done = capsys.readouterr().out
    assert "REMOVE step 1" in done and "0 added, 1 changed." in done
    after = snapshot()
    assert after["game.Attempt"] == before["game.Attempt"]
    assert after["game.DishProgress"] == before["game.DishProgress"]
    assert after["content.ReferencePhoto"] == before["content.ReferencePhoto"]
    edited.refresh_from_db()
    assert (edited.name, edited.published, bool(edited.image)) == ("Carbonara", True, True)
    steps = list(edited.steps.all())
    assert [step.order for step in steps] == [1, 2, 3, 4, 5]
    assert steps[0] == with_photo and steps[0].image == with_photo.image
    assert steps[-1].text == "Eat." and steps[-1].ingredients.get().key == "spaghetti"

    before = snapshot()
    run_import(out, overwrite=True)
    assert snapshot() == before


def test_an_edited_or_moved_step_keeps_its_photo(edited, out):
    step = edited.steps.exclude(image="").first()
    export(out)

    def edit(content):
        content["steps"][1]["text"] += " Keep the fat."
        content["steps"].insert(0, content["steps"].pop(1))

    change(out / CARBONARA, edit)
    run_import(out, overwrite=True)
    first = edited.steps.first()
    assert edited.steps.count() == 5
    assert (first.pk, first.image.name) == (step.pk, step.image.name)
    assert first.text.endswith("Keep the fat.")


def test_a_new_step_does_not_get_the_photo_of_a_removed_one(edited, out):
    photo_name = edited.steps.exclude(image="").first().image.name
    export(out)

    def edit(content):
        del content["steps"][1]
        content["steps"].append({"text": "Eat.", "ingredients": []})

    change(out / CARBONARA, edit)
    run_import(out, overwrite=True)
    assert not edited.steps.last().image
    assert photo_name not in [step.image.name for step in edited.steps.all()]
    assert edited.image.storage.exists(photo_name)


def test_uploads_win_over_links(edited, out):
    export(out)
    link = "https://cdn.example.com/b.jpg"
    change(out / CARBONARA, lambda c: [s.update(image=link) for s in c["steps"]])
    before = edited.steps.all()[1].image.name
    run_import(out, overwrite=True)
    names = [step.image.name for step in edited.steps.all()]
    assert names == [link, before, link, link, link]


@pytest.mark.parametrize("overwrite", [False, True])
@pytest.mark.parametrize(
    ("selected", "touched"),
    [
        ({"country": "ITA"}, {"ITA"}),
        ({"dish": "ita-lasagne"}, {"ita-lasagne"}),
        ({"country": "ITA", "dish": "ita-lasagne"}, {"ita-lasagne"}),
    ],
)
def test_only_the_selection_is_touched(imported, out, selected, touched, overwrite):
    export(out)
    for path in out.glob("*/recipes.json"):
        change(path, lambda c: [dish.update(about="New") for dish in c["dishes"]])
    change(out / "countries.json", lambda c: [x.update(name="New") for x in c["countries"]])
    if not overwrite:
        Dish.objects.filter(pk__in=["ita-lasagne", "per-ceviche"]).delete()

    run_import(out, overwrite=overwrite, **selected)
    dishes = set(Dish.objects.filter(about="New").values_list("pk", flat=True))
    italian = {pk for pk in Dish.objects.values_list("pk", flat=True) if pk.startswith("ita-")}
    everything = overwrite and touched == {"ITA"}
    assert dishes == (italian if everything else {"ita-lasagne"})
    assert set(Country.objects.filter(name="New").values_list("pk", flat=True)) == (
        {"ITA"} if everything else set()
    )
    assert overwrite or not Dish.objects.filter(pk="per-ceviche").exists()


def test_export_only_the_selection(edited, out, tmp_path):
    def files(folder):
        return {path.relative_to(folder).as_posix() for path in folder.rglob("*") if path.is_file()}

    assert files(export(out, dish="ita-carbonara")) == {
        "countries.json",
        "ITA/recipes.json",
        CARBONARA,
    }
    before = snapshot()
    run_import(out, overwrite=True)  # A partial folder is complete in itself.
    assert snapshot() == before
    assert len(files(export(tmp_path / "country", country="ITA"))) == 7
    for selected in ({"country": "XXX"}, {"dish": "x"}, {"country": "PER", "dish": "ita-lasagne"}):
        with pytest.raises(CommandError, match="There is no"):
            export(tmp_path / "none", **selected)
        with pytest.raises(CommandError, match="There is no"):
            run_import(tmp_path / "country", **selected)


def test_a_folder_with_mistakes_changes_nothing(edited, out, capsys):
    export(out)

    def spoil(content):
        first, second, third, *_ = content["dishes"]
        first["name"] = "Changed"
        first["servngs"] = 2
        second["timeMinutes"] = "25"
        second["ingredients"][0]["amount"] = 1.23456
        third["difficulty"] = "Impossible"
        third["image"] = "photo.jpg"
        third["pack"] = "nope"
        del third["about"]

    change(out / "ITA/recipes.json", spoil)
    change(out / CARBONARA, lambda c: c["steps"][0]["ingredients"].append("unicorn"))
    (out / "PER/recipes.json").write_text("{ broken", encoding="utf-8")
    (out / "MEX/steps/mex-guacamole.json").unlink()
    before = snapshot()
    with pytest.raises(CommandError, match="Nothing was changed"):
        run_import(out, overwrite=True)
    printed = capsys.readouterr().out
    for expected in [
        "unknown key 'servngs'",
        "timeMinutes: '25' has the wrong type",
        "3 decimal places",
        "'Impossible' is not a valid choice",
        "must be a full https URL or null, not 'photo.jpg'",
        "there is no pack 'nope'",
        '"about" is missing',
        "'unicorn' is not an ingredient of the dish",
        "PER/recipes.json: cannot be read",
        "MEX/steps/mex-guacamole.json: the file is missing",
    ]:
        assert expected in printed
    assert snapshot() == before


def test_an_error_while_saving_changes_nothing(edited, out, monkeypatch):
    export(out)
    for path in out.glob("*/recipes.json"):
        change(path, lambda c: [dish.update(about="New") for dish in c["dishes"]])
    before = snapshot()
    saved = []

    def fail_late(self, *args, **kwargs):
        saved.append(self)
        if len(saved) == 10:
            raise RuntimeError
        return Dish.__base__.save(self, *args, **kwargs)

    monkeypatch.setattr(Dish, "save", fail_late)
    with pytest.raises(RuntimeError):
        run_import(out, overwrite=True)
    assert len(saved) == 10 and snapshot() == before


def test_files_saved_by_a_windows_editor(imported, out):
    export(out)
    path = out / "ITA/recipes.json"
    path.write_text(path.read_text(encoding="utf-8"), encoding="utf-8-sig", newline="\r\n")
    before = snapshot()
    run_import(out, overwrite=True)
    assert snapshot() == before


# Photos


def test_exported_photos_are_unchanged(edited, out, tmp_path, capsys, media_root, monkeypatch):
    secret = media_root / "attempts" / "secret.jpg"
    secret.parent.mkdir(parents=True, exist_ok=True)
    secret.write_bytes(b"private")
    old = edited.reference_photos.last()  # Stored before names had a hash.
    old.image.name = old.image.storage.save("references/old.jpg", ContentFile(b"old photo"))
    old.save()

    call_command("export_images", out=out)
    printed = capsys.readouterr().out
    assert "Exported 4 photos" in printed and "1 photos are links" in printed
    names = {path.name for path in out.iterdir()}
    assert names == {
        f"ita-carbonara{end}" for end in (".webp", "-step-2.webp", "-ref-1.webp", "-ref-2.jpg")
    }
    with edited.image.open() as file:
        assert (out / "ita-carbonara.webp").read_bytes() == file.read()
    with pytest.raises(CommandError, match="Use a new folder"):
        call_command("export_images", out=out)

    before = snapshot()
    with monkeypatch.context() as patch:
        patch.setattr("content.management.commands.import_images.process_image", None)
        call_command("import_images", out)
    assert "Uploaded 0, unchanged 4." in capsys.readouterr().out
    assert snapshot() == before


def test_a_missing_photo_does_not_stop_the_others(edited, out, capsys):
    edited.image.storage.delete(edited.image.name)
    with pytest.raises(CommandError, match="1 photos could not"):
        call_command("export_images", out=out)
    assert len(list(out.iterdir())) == 3


def test_photos_of_the_selection_only(edited, out, tmp_path, capsys):
    other = Dish.objects.get(pk="per-ceviche")
    give_photo(other, "black")
    call_command("export_images", out=out, country="PER")
    assert [path.name for path in out.iterdir()] == ["per-ceviche.webp"]

    folder = tmp_path / "photos"
    folder.mkdir()
    for name in ("per-ceviche", "ita-carbonara", "ita-lasagne"):
        shutil.copy(out / "per-ceviche.webp", folder / f"{name}.webp")
    before = snapshot()
    call_command("import_images", folder, country="ITA", dry_run=True)
    assert "Would upload 2" in capsys.readouterr().out and snapshot() == before

    call_command("import_images", folder, dish="ita-lasagne")
    assert "Uploaded 1, unchanged 0." in capsys.readouterr().out
    changed = [row for row in snapshot()["content.Dish"] if row not in before["content.Dish"]]
    assert [row[0] for row in changed] == ["ita-lasagne"]


# Which database


def test_another_host_asks_first(edited, out, tmp_path, monkeypatch, capsys):
    export(out)
    photos = tmp_path / "photos"
    call_command("export_images", out=photos)
    Image.new("RGB", (9, 9)).save(photos / "ita-lasagne.png")
    Dish.objects.filter(pk="per-ceviche").delete()
    monkeypatch.setattr(common, "database_host", lambda: "db.example.com")
    before = snapshot()
    answers = []

    def answer(text):
        def ask(prompt):
            assert "db.example.com" in prompt
            answers.append(text)
            return text

        monkeypatch.setattr("builtins.input", ask)

    def nobody(prompt):
        raise EOFError

    commands = [("import_content", (), {"folder": out}), ("import_images", (photos,), {})]
    for name, args, options in commands:
        capsys.readouterr()
        call_command(name, *args, dry_run=True, **options)  # Writes nothing: no question.
        assert capsys.readouterr().out.startswith("Database host: db.example.com")
        for refused in ("no", ""):
            answer(refused)
            with pytest.raises(CommandError, match="Cancelled"):
                call_command(name, *args, **options)
        monkeypatch.setattr("builtins.input", nobody)
        with pytest.raises(CommandError, match="--yes"):
            call_command(name, *args, **options)
        assert snapshot() == before

    answer("yes")
    run_import(out)
    assert Dish.objects.filter(pk="per-ceviche").exists()
    asked = len(answers)
    call_command("import_images", photos, yes=True)
    assert len(answers) == asked
    assert Dish.objects.get(pk="ita-lasagne").image


@pytest.mark.parametrize(
    ("host", "local"),
    [
        ("localhost", True),
        ("127.0.0.1", True),
        ("/var/run/postgresql", True),
        ("db", False),
        ("localhost.example.com", False),
        ("dpg-1.frankfurt-postgres.render.com", False),
    ],
)
def test_local_hosts(host, local):
    assert common.is_local(host) is local
