"""The real settings, but never R2, whatever the local .env says."""

import os

os.environ["R2_ACCESS_KEY_ID"] = ""  # Set before .env is read, which does not replace it.

from mikhuy.settings import *  # noqa: E402, F403
