import uuid

import requests
from django.conf import settings
from django.core.files.base import ContentFile
from django.core.files.storage import storages
from django.core.management.base import BaseCommand, CommandError

TIMEOUT = 20


class Command(BaseCommand):
    help = (
        "Check both R2 buckets: save a small test file, read it, fetch its URL and delete it. "
        'Files in "attempts" must not open without a signature.'
    )

    def handle(self, *args, **options):
        if not settings.R2_ENABLED:
            raise CommandError("R2 is not configured: R2_ACCESS_KEY_ID is empty.")
        failed = [alias for alias in ("content", "attempts") if not self.check_storage(alias)]
        if failed:
            raise CommandError(f"R2 check failed for: {', '.join(failed)}.")
        self.stdout.write(self.style.SUCCESS("R2 works."))

    def check_storage(self, alias) -> bool:
        self.stdout.write(f"{alias}:")
        text = f"mikhuy {uuid.uuid4()}".encode()
        storage, name, passed = None, None, False
        try:
            storage = storages[alias]
            name = storage.save(f"check-r2/{uuid.uuid4()}.txt", ContentFile(text))
            self.report("saved")
            with storage.open(name) as file:
                self.expect(file.read() == text, "read back")
            url = storage.url(name)
            self.report(f"URL: {url}")
            response = requests.get(url, timeout=TIMEOUT)
            self.expect(
                response.status_code == 200 and response.content == text,
                f"fetched over HTTP (status {response.status_code})",
            )
            if alias == "attempts":
                status = requests.get(url.partition("?")[0], timeout=TIMEOUT).status_code
                self.expect(status in (400, 401, 403), f"refused unsigned (status {status})")
            passed = True
        except Exception as error:  # Whatever goes wrong, report it and check the other one.
            self.report(f"FAILED: {type(error).__name__}: {error}")
        if name:
            try:
                storage.delete(name)
                self.report("deleted")
            except Exception as error:
                self.report(f"FAILED to delete {name}: {type(error).__name__}: {error}")
                passed = False
        return passed

    def expect(self, condition, step):
        if not condition:
            raise CommandError(f"not {step}")
        self.report(step)

    def report(self, line):
        """Signed URLs, and errors that quote them, contain the access key ID."""
        for options in (settings.STORAGES[alias].get("OPTIONS", {}) for alias in settings.STORAGES):
            for secret in (options.get("access_key"), options.get("secret_key")):
                if secret:
                    line = line.replace(secret, "***")
        self.stdout.write(f"  {line}")
