import logging
import os
import tempfile
import time

from lib.database.database import warmup_pool
from lib.queue import job_queue
from lib.settings import settings
from lib.storage import storage_client

logger = logging.getLogger(__name__)
logging.basicConfig(level=logging.INFO)


class TranscriptionService:
    def __init__(self) -> None:
        self._model = None
        self._model_name = os.environ.get("WHISPER_MODEL", "small")
        self._device = os.environ.get("WHISPER_DEVICE", "cpu")
        self._compute_type = os.environ.get("WHISPER_COMPUTE_TYPE", "int8")

    def _load_model(self):
        if self._model is None:
            from faster_whisper import WhisperModel

            logger.info("Loading Whisper model %s on %s", self._model_name, self._device)
            self._model = WhisperModel(self._model_name, device=self._device, compute_type=self._compute_type)
        return self._model

    def transcribe(self, audio_path: str) -> tuple[str, str]:
        model = self._load_model()
        segments, info = model.transcribe(audio_path, beam_size=5)
        text = " ".join(segment.text.strip() for segment in segments)
        return info.language or "en", text


class TranslationService:
    def __init__(self) -> None:
        self._initialized = False

    def _ensure_packages(self) -> None:
        if self._initialized:
            return
        try:
            import argostranslate.package
            import argostranslate.translate

            argostranslate.package.update_package_index()
            available = argostranslate.package.get_available_packages()
            installed = argostranslate.package.get_installed_packages()
            installed_pairs = {(p.from_code, p.to_code) for p in installed}
            for pkg in available:
                if (pkg.from_code, pkg.to_code) not in installed_pairs and pkg.from_code == "en":
                    logger.info("Installing translation package %s -> %s", pkg.from_code, pkg.to_code)
                    download_path = pkg.download()
                    argostranslate.package.install_from_path(download_path)
            self._initialized = True
        except Exception as exc:
            logger.warning("Argos Translate init failed, translation disabled: %s", exc)
            self._initialized = True

    def translate(self, text: str, source_lang: str, target_lang: str) -> str | None:
        if source_lang == target_lang or not text.strip():
            return None
        self._ensure_packages()
        try:
            import argostranslate.translate

            return argostranslate.translate.translate(text, source_lang, target_lang)
        except Exception as exc:
            logger.warning("Translation failed: %s", exc)
            return None


class AIWorker:
    def __init__(self) -> None:
        from api_service.tables import TranscriptTable, TranslationTable, VoiceMessageTable

        self._transcription = TranscriptionService()
        self._translation = TranslationService()
        self._message_table = VoiceMessageTable()
        self._transcript_table = TranscriptTable()
        self._translation_table = TranslationTable()

    def process_job(self, job: dict) -> None:
        message_uuid = job["message_uuid"]
        minio_key = job["minio_key"]
        target_language = job.get("target_language", "en")

        logger.info("Processing transcription job for message %s", message_uuid)
        audio_bytes = storage_client.get_object_bytes(minio_key)

        with tempfile.NamedTemporaryFile(suffix=".webm", delete=True) as tmp:
            tmp.write(audio_bytes)
            tmp.flush()
            source_lang, text = self._transcription.transcribe(tmp.name)

        self._transcript_table.create(
            message_uuid=message_uuid,
            source_language=source_lang,
            text=text,
            model_name=f"faster-whisper-{self._transcription._model_name}",
        )

        translated = self._translation.translate(text, source_lang, target_language)
        if translated:
            self._translation_table.create(
                message_uuid=message_uuid,
                target_language=target_language,
                text=translated,
                model_name="argos-translate",
            )

        self._message_table.mark_ready(message_uuid)
        logger.info("Message %s ready with transcript", message_uuid)

    def run_forever(self, poll_interval: float = 1.0) -> None:
        warmup_pool()
        storage_client.ensure_bucket()
        logger.info("AI worker started, listening on queue %s", settings.transcription_queue)
        while True:
            try:
                job = job_queue.dequeue(timeout=5)
            except Exception as exc:
                logger.warning("Queue dequeue failed, retrying: %s", exc)
                time.sleep(poll_interval)
                continue
            if job is None:
                time.sleep(poll_interval)
                continue
            try:
                self.process_job(job)
            except Exception as exc:
                logger.exception("Failed to process job %s: %s", job, exc)


if __name__ == "__main__":
    AIWorker().run_forever()
