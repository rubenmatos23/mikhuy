FROM python:3.12-slim

COPY --from=ghcr.io/astral-sh/uv:0.13 /uv /usr/local/bin/uv

# The environment lives outside /app, so docker-compose can mount the code over /app.
ENV PYTHONUNBUFFERED=1 \
    PYTHONDONTWRITEBYTECODE=1 \
    UV_LINK_MODE=copy \
    UV_PYTHON_DOWNLOADS=never \
    UV_PROJECT_ENVIRONMENT=/opt/venv \
    PATH="/opt/venv/bin:$PATH"

WORKDIR /app

COPY pyproject.toml uv.lock ./
RUN uv sync --frozen --no-dev

COPY . .
# Throwaway values: collectstatic needs settings, not a real key or database.
RUN DJANGO_SECRET_KEY=build JWT_SIGNING_KEY=build DATABASE_URL=postgres://build/build python manage.py collectstatic --noinput

RUN useradd --system --no-create-home app && mkdir -p media && chown app media
USER app

EXPOSE 8000
# AI scoring can take two tries of 25 s plus the storage, so the timeout is well above that.
CMD ["sh", "-c", "exec gunicorn mikhuy.wsgi --bind 0.0.0.0:${PORT:-8000} --workers 2 --timeout 90"]
