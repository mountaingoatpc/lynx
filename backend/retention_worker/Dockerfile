FROM python:3.12-slim
COPY --from=ghcr.io/astral-sh/uv:latest /uv /uvx /bin/

WORKDIR /app
COPY pyproject.toml ./
RUN uv pip install --system --no-cache -r pyproject.toml

COPY retention_worker/ ./retention_worker/
COPY api_service/tables.py ./api_service/tables.py
COPY api_service/__init__.py ./api_service/__init__.py
COPY lib/ ./lib/

ENV PYTHONUNBUFFERED=1
ENV RETENTION_INTERVAL_SECONDS=900

CMD ["python", "-m", "retention_worker.worker"]
