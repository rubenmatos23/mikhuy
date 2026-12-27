"""What the content commands share: which database, which dishes, and asking before writing."""

from django.core.files.storage import FileSystemStorage
from django.core.management.base import CommandError
from django.db import connection

from content.images import content_storage
from content.models import Country, Dish

LOCAL_HOSTS = {"localhost", "127.0.0.1", "::1"}


def database_host() -> str:
    """The host that we are really connected to, wherever it was set."""
    connection.ensure_connection()
    return connection.connection.info.host


def is_local(host) -> bool:
    return host in LOCAL_HOSTS or host.startswith("/")  # A path is a socket on this machine.


def announce(command, storage=False):
    """Every content command starts with this."""
    name = connection.settings_dict["NAME"]
    command.stdout.write(f"Database host: {database_host()} (database {name})")
    if storage:
        command.stdout.write(f"Content images: {storage_place()}")


def storage_place():
    storage = content_storage()
    if isinstance(storage, FileSystemStorage):
        return f"local folder {storage.location}"
    return f"R2 bucket {storage.bucket_name}"


def confirm(yes):
    """Ask before writing to a database that is not on this machine."""
    host = database_host()
    if yes or is_local(host):
        return
    try:
        answer = input(f'This writes to the database on {host}. Type "yes" to continue: ')
    except EOFError:
        raise CommandError("Nobody to ask. Use --yes to write to this host.") from None
    if answer.strip().lower() != "yes":
        raise CommandError("Cancelled. Nothing was changed.")


def add_selection(parser):
    parser.add_argument("--country", type=str.upper, help="Only this country, for example ITA.")
    parser.add_argument("--dish", type=str.lower, help="Only this dish, for example ita-carbonara.")


def add_yes(parser):
    parser.add_argument(
        "--yes", action="store_true", help="Do not ask before writing to another host."
    )


def selection(country, dish):
    """The selected countries and dishes of the database, published or not."""
    countries, dishes = Country.objects.all(), Dish.objects.all()
    if country:
        countries = countries.filter(pk=country)
        if not countries:
            raise CommandError(f"There is no country {country} in the database.")
        dishes = dishes.filter(country=country)
    if dish:
        dishes = dishes.filter(pk=dish)
        if not dishes:
            place = f"{country} in the database" if country else "the database"
            raise CommandError(f"There is no dish {dish} in {place}.")
        countries = countries.filter(dishes=dish)
    return countries, dishes


def new_files(folder, names, by_stem=False):
    """Refuse to write over files that are there already: they may have been edited."""
    if folder.exists() and not folder.is_dir():
        raise CommandError(f"{folder} is not a folder.")
    if by_stem:
        there = {file.stem.lower() for file in folder.iterdir()} if folder.is_dir() else set()
        clash = [name for name in names if name.lower() in there]
    else:
        clash = [name for name in names if (folder / name).exists()]
    if clash:
        raise CommandError(
            f"{folder} already has {clash[0]}. Use a new folder, so that no edits are lost."
        )
