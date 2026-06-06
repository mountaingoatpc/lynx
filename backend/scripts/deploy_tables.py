import logging
import sys

sys.path.insert(0, ".")

from api_service.tables import (
    ChannelMemberTable,
    ChannelTable,
    TranscriptTable,
    TranslationTable,
    UserLoginTable,
    VoiceMessageTable,
)
from lib.database.database import Database

logging.basicConfig(level=logging.INFO)
logger = logging.getLogger(__name__)

ALL_TABLES = [
    UserLoginTable(),
    ChannelTable(),
    ChannelMemberTable(),
    VoiceMessageTable(),
    TranscriptTable(),
    TranslationTable(),
]


def migrate_user_profile() -> None:
    db = Database()
    with db:
        table_exists = db.execute(
            """
            SELECT 1 FROM information_schema.tables
            WHERE table_schema = 'public' AND table_name = 'user_login'
            """,
            fetch=True,
        )
        if not table_exists:
            return

        db.execute("ALTER TABLE public.user_login ADD COLUMN IF NOT EXISTS first_name TEXT")
        db.execute("ALTER TABLE public.user_login ADD COLUMN IF NOT EXISTS last_name TEXT")
        db.execute("ALTER TABLE public.user_login ADD COLUMN IF NOT EXISTS username TEXT")
        db.execute(
            "CREATE UNIQUE INDEX IF NOT EXISTS idx_user_login_username ON public.user_login (username)"
        )

        rows = db.execute("SELECT uuid, email, display_name, first_name, last_name, username FROM public.user_login", fetch=True) or []
        for row in rows:
            user_uuid = str(row["uuid"])
            first_name = (row.get("first_name") or "").strip()
            last_name = (row.get("last_name") or "").strip()
            username = (row.get("username") or "").strip()
            display_name = (row.get("display_name") or "").strip()

            if not first_name:
                parts = (display_name or "User").split(" ", 1)
                first_name = parts[0]
                last_name = last_name or (parts[1] if len(parts) > 1 else "")

            if not username:
                base = row["email"].split("@")[0].lower().replace(".", "_")[:20]
                username = f"{base}_{user_uuid[:8]}"

            if not display_name:
                display_name = f"{first_name} {last_name}".strip()

            db.execute(
                """
                UPDATE public.user_login
                SET first_name = %s, last_name = %s, username = %s, display_name = %s
                WHERE uuid = %s
                """,
                params=(first_name, last_name, username.lower(), display_name, user_uuid),
            )

    logger.info("User profile migration complete.")


def deploy(reset: bool = False) -> None:
    db = Database()
    with db:
        if reset:
            logger.warning("RESETTING: Dropping all tables...")
            for table in reversed(ALL_TABLES):
                db.drop_table(table)
                logger.info("  Dropped: %s", table.fully_qualified_name)

    migrate_user_profile()

    db = Database()
    with db:
        logger.info("Creating tables...")
        for table in ALL_TABLES:
            db.create_table(table)
            logger.info("  Created: %s", table.fully_qualified_name)

    logger.info("Schema deployment complete.")


if __name__ == "__main__":
    deploy(reset="--reset" in sys.argv)
