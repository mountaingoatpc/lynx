import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI

from ai_service.worker import AIWorker

logger = logging.getLogger(__name__)
logging.basicConfig(level=logging.INFO)

_worker: AIWorker | None = None


@asynccontextmanager
async def lifespan(app: FastAPI):
    import threading

    global _worker
    _worker = AIWorker()
    thread = threading.Thread(target=_worker.run_forever, daemon=True)
    thread.start()
    logger.info("AI service worker thread started")
    yield


app = FastAPI(title="Lynx AI Service", version="0.1.0", lifespan=lifespan)


@app.get("/health")
async def health_check():
    return {"status": "healthy"}


if __name__ == "__main__":
    import uvicorn


    uvicorn.run("ai_service.app:app", host="0.0.0.0", port=int(__import__("os").environ.get("PORT", "8001")))
