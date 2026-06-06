import json
import logging
from typing import Any

import redis

from lib.settings import settings

logger = logging.getLogger(__name__)
_redis_client: redis.Redis | None = None


def get_redis() -> redis.Redis:
    global _redis_client
    if _redis_client is None:
        _redis_client = redis.from_url(settings.redis_url, decode_responses=True)
    return _redis_client


class JobQueue:
    def __init__(self, queue_name: str | None = None) -> None:
        self._queue_name = queue_name or settings.transcription_queue

    def enqueue(self, payload: dict[str, Any]) -> None:
        get_redis().rpush(self._queue_name, json.dumps(payload))
        logger.info("Enqueued job on %s: %s", self._queue_name, payload.get("message_uuid"))

    def dequeue(self, timeout: int = 5) -> dict[str, Any] | None:
        try:
            result = get_redis().blpop(self._queue_name, timeout=timeout)
        except redis.TimeoutError:
            return None
        if result is None:
            return None
        _, raw = result
        return json.loads(raw)


job_queue = JobQueue()
