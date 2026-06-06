import logging
import os
import time

from api_service.tables import VoiceMessageTable
from lib.database.database import warmup_pool
from lib.storage import storage_client

logger = logging.getLogger(__name__)
logging.basicConfig(level=logging.INFO)


class RetentionWorker:
    def __init__(self, interval_seconds: int = 900) -> None:
        self._interval = interval_seconds
        self._message_table = VoiceMessageTable()

    def run_once(self) -> int:
        expired = self._message_table.list_expired()
        count = 0
        for message in expired:
            minio_key = message.get("minio_key")
            if minio_key:
                storage_client.delete_object(minio_key)
            self._message_table.mark_expired(str(message["uuid"]))
            count += 1
            logger.info("Expired audio for message %s", message["uuid"])
        return count

    def run_forever(self) -> None:
        warmup_pool()
        logger.info("Retention worker started, interval=%ss", self._interval)
        while True:
            try:
                count = self.run_once()
                if count:
                    logger.info("Processed %d expired messages", count)
            except Exception as exc:
                logger.exception("Retention sweep failed: %s", exc)
            time.sleep(self._interval)


if __name__ == "__main__":
    interval = int(os.environ.get("RETENTION_INTERVAL_SECONDS", "900"))
    RetentionWorker(interval_seconds=interval).run_forever()
