"""The real settings, but never R2 or the paid AI, whatever the local .env says."""

import os

# Set before .env is read, which does not replace them.
os.environ["R2_ACCESS_KEY_ID"] = ""
os.environ["SCORER"] = "fake"
os.environ["ANTHROPIC_API_KEY"] = ""

from mikhuy.settings import *  # noqa: E402, F403
