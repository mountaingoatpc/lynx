FROM python:3.12-slim
COPY --from=ghcr.io/astral-sh/uv:latest /uv /uvx /bin/

RUN apt-get update && apt-get install -y --no-install-recommends ffmpeg && rm -rf /var/lib/apt/lists/*

WORKDIR /app
COPY pyproject.toml ./
RUN uv pip install --system --no-cache -r pyproject.toml && \
    uv pip install --system --no-cache "faster-whisper>=1.1.0" "argostranslate>=1.9.0"

COPY ai_service/ ./ai_service/
COPY api_service/tables.py ./api_service/tables.py
COPY api_service/__init__.py ./api_service/__init__.py
COPY lib/ ./lib/

ENV PYTHONUNBUFFERED=1
ENV PORT=8001
ENV WHISPER_MODEL=small
ENV WHISPER_DEVICE=cpu
ENV WHISPER_COMPUTE_TYPE=int8
EXPOSE 8001

HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
    CMD python -c "import os; import urllib.request; urllib.request.urlopen(f'http://localhost:{os.environ.get(\"PORT\",\"8001\")}/health')"

CMD sh -c "uvicorn ai_service.app:app --host 0.0.0.0 --port ${PORT:-8001}"
