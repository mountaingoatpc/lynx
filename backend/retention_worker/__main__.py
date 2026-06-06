"""Retention worker entry point."""
from retention_worker.worker import RetentionWorker

if __name__ == "__main__":
    RetentionWorker().run_forever()
