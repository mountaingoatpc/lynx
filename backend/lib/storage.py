import io
import logging
from datetime import timedelta
from urllib.parse import urlparse

from minio import Minio
from minio.error import S3Error

from lib.settings import settings

logger = logging.getLogger(__name__)


class StorageClient:
    def __init__(self) -> None:
        endpoint = settings.minio_endpoint
        if "://" in endpoint:
            parsed = urlparse(endpoint)
            endpoint = parsed.netloc or parsed.path
            secure = parsed.scheme == "https"
        else:
            secure = settings.minio_secure
        self._client = Minio(
            endpoint,
            access_key=settings.minio_access_key,
            secret_key=settings.minio_secret_key,
            secure=secure,
        )
        self._bucket = settings.minio_bucket

    def ensure_bucket(self) -> None:
        if not self._client.bucket_exists(self._bucket):
            self._client.make_bucket(self._bucket)
            logger.info("Created MinIO bucket: %s", self._bucket)

    def upload_bytes(self, object_key: str, data: bytes, content_type: str = "audio/webm") -> str:
        self.ensure_bucket()
        self._client.put_object(
            self._bucket,
            object_key,
            io.BytesIO(data),
            length=len(data),
            content_type=content_type,
        )
        return object_key

    def get_presigned_url(self, object_key: str, expires: timedelta = timedelta(hours=1)) -> str:
        return self._client.presigned_get_object(self._bucket, object_key, expires=expires)

    def delete_object(self, object_key: str) -> None:
        try:
            self._client.remove_object(self._bucket, object_key)
        except S3Error as exc:
            logger.warning("Failed to delete object %s: %s", object_key, exc)

    def get_object_bytes(self, object_key: str) -> bytes:
        response = self._client.get_object(self._bucket, object_key)
        try:
            return response.read()
        finally:
            response.close()
            response.release_conn()


storage_client = StorageClient()
