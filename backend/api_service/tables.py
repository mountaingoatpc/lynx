from typing import Any

from lib.database.database import Database
from lib.database.schemas import Column, ColumnType, Index, Record, Table


def display_name_for(row: dict[str, Any]) -> str:
    first = (row.get("first_name") or "").strip()
    last = (row.get("last_name") or "").strip()
    if first or last:
        return f"{first} {last}".strip()
    return (row.get("display_name") or row.get("username") or row.get("email") or "").strip()


def livekit_name_for(row: dict[str, Any]) -> str:
    """Short handle shown in PTT talking indicators (prefers username)."""
    username = (row.get("username") or "").strip()
    if username:
        return username
    return display_name_for(row)


class UserLoginTable(Table):
    name: str = "user_login"
    columns: list[Column] = [
        Column(name="uuid", column_type=ColumnType.UUID, primary_key=True, default="gen_random_uuid()"),
        Column(name="email", column_type=ColumnType.TEXT, nullable=False, unique=True),
        Column(name="password_hash", column_type=ColumnType.TEXT, nullable=False),
        Column(name="first_name", column_type=ColumnType.TEXT, nullable=False, default="''"),
        Column(name="last_name", column_type=ColumnType.TEXT, nullable=False, default="''"),
        Column(name="username", column_type=ColumnType.TEXT, nullable=False, unique=True),
        Column(name="display_name", column_type=ColumnType.TEXT, nullable=False),
        Column(name="created_at", column_type=ColumnType.TIMESTAMPTZ, default="now()"),
        Column(name="updated_at", column_type=ColumnType.TIMESTAMPTZ, default="now()"),
    ]
    indexes: list[Index] = [
        Index(name="idx_user_login_email", columns=["email"], unique=True),
        Index(name="idx_user_login_username", columns=["username"], unique=True),
    ]

    def get_by_email(self, email: str) -> dict[str, Any] | None:
        db = Database()
        with db:
            result = db.execute(
                f"SELECT * FROM {self.fully_qualified_name} WHERE email = %s",
                params=(email,),
                fetch=True,
            )
        return result[0] if result else None

    def get_by_uuid(self, uuid: str) -> dict[str, Any] | None:
        db = Database()
        with db:
            result = db.execute(
                f"SELECT * FROM {self.fully_qualified_name} WHERE uuid = %s",
                params=(uuid,),
                fetch=True,
            )
        return result[0] if result else None

    def get_by_username(self, username: str) -> dict[str, Any] | None:
        db = Database()
        with db:
            result = db.execute(
                f"SELECT * FROM {self.fully_qualified_name} WHERE username = %s",
                params=(username.lower(),),
                fetch=True,
            )
        return result[0] if result else None

    def create(
        self,
        email: str,
        password_hash: str,
        first_name: str,
        last_name: str,
        username: str,
    ) -> dict[str, Any] | None:
        display_name = f"{first_name} {last_name}".strip()
        db = Database()
        with db:
            return db.insert(
                self,
                Record(
                    data={
                        "email": email,
                        "password_hash": password_hash,
                        "first_name": first_name,
                        "last_name": last_name,
                        "username": username.lower(),
                        "display_name": display_name,
                    }
                ),
            )

    def list_all(self) -> list[dict[str, Any]]:
        db = Database()
        with db:
            return (
                db.execute(
                    f"""
                    SELECT uuid, email, first_name, last_name, username, display_name, created_at, updated_at
                    FROM {self.fully_qualified_name}
                    ORDER BY display_name ASC
                    """,
                    fetch=True,
                )
                or []
            )

    def search(self, query: str, exclude_uuid: str | None = None, limit: int = 10) -> list[dict[str, Any]]:
        pattern = f"%{query}%"
        db = Database()
        with db:
            if exclude_uuid:
                return (
                    db.execute(
                        f"""
                        SELECT uuid, email, first_name, last_name, username, display_name
                        FROM {self.fully_qualified_name}
                        WHERE uuid != %s
                          AND (
                            display_name ILIKE %s OR email ILIKE %s OR username ILIKE %s
                            OR first_name ILIKE %s OR last_name ILIKE %s
                          )
                        ORDER BY display_name ASC
                        LIMIT %s
                        """,
                        params=(exclude_uuid, pattern, pattern, pattern, pattern, pattern, limit),
                        fetch=True,
                    )
                    or []
                )
            return (
                db.execute(
                    f"""
                    SELECT uuid, email, first_name, last_name, username, display_name
                    FROM {self.fully_qualified_name}
                    WHERE display_name ILIKE %s OR email ILIKE %s OR username ILIKE %s
                       OR first_name ILIKE %s OR last_name ILIKE %s
                    ORDER BY display_name ASC
                    LIMIT %s
                    """,
                    params=(pattern, pattern, pattern, pattern, pattern, limit),
                    fetch=True,
                )
                or []
            )


class ChannelTable(Table):
    name: str = "channels"
    columns: list[Column] = [
        Column(name="uuid", column_type=ColumnType.UUID, primary_key=True, default="gen_random_uuid()"),
        Column(name="name", column_type=ColumnType.TEXT, nullable=False),
        Column(name="description", column_type=ColumnType.TEXT, nullable=True),
        Column(name="created_by", column_type=ColumnType.UUID, nullable=False),
        Column(name="default_language", column_type=ColumnType.TEXT, nullable=False, default="'en'"),
        Column(name="created_at", column_type=ColumnType.TIMESTAMPTZ, default="now()"),
        Column(name="updated_at", column_type=ColumnType.TIMESTAMPTZ, default="now()"),
    ]
    indexes: list[Index] = [
        Index(name="idx_channels_created_by", columns=["created_by"]),
    ]

    def get_all(self) -> list[dict[str, Any]]:
        db = Database()
        with db:
            return (
                db.execute(
                    f"SELECT * FROM {self.fully_qualified_name} ORDER BY created_at DESC",
                    fetch=True,
                )
                or []
            )

    def get_by_uuid(self, uuid: str) -> dict[str, Any] | None:
        db = Database()
        with db:
            result = db.execute(
                f"SELECT * FROM {self.fully_qualified_name} WHERE uuid = %s",
                params=(uuid,),
                fetch=True,
            )
        return result[0] if result else None

    def create(self, name: str, created_by: str, description: str | None = None) -> dict[str, Any] | None:
        db = Database()
        with db:
            return db.insert(
                self,
                Record(data={"name": name, "created_by": created_by, "description": description}),
            )


class ChannelMemberTable(Table):
    name: str = "channel_members"
    columns: list[Column] = [
        Column(name="uuid", column_type=ColumnType.UUID, primary_key=True, default="gen_random_uuid()"),
        Column(name="channel_uuid", column_type=ColumnType.UUID, nullable=False),
        Column(name="user_uuid", column_type=ColumnType.UUID, nullable=False),
        Column(name="role", column_type=ColumnType.TEXT, nullable=False, default="'member'"),
        Column(name="created_at", column_type=ColumnType.TIMESTAMPTZ, default="now()"),
    ]
    indexes: list[Index] = [
        Index(name="idx_channel_members_channel", columns=["channel_uuid"]),
        Index(name="idx_channel_members_user", columns=["user_uuid"]),
        Index(name="idx_channel_members_unique", columns=["channel_uuid", "user_uuid"], unique=True),
    ]

    def is_member(self, channel_uuid: str, user_uuid: str) -> bool:
        db = Database()
        with db:
            result = db.execute(
                f"SELECT 1 FROM {self.fully_qualified_name} WHERE channel_uuid = %s AND user_uuid = %s",
                params=(channel_uuid, user_uuid),
                fetch=True,
            )
        return bool(result)

    def add_member(self, channel_uuid: str, user_uuid: str, role: str = "member") -> dict[str, Any] | None:
        if self.is_member(channel_uuid, user_uuid):
            return None
        db = Database()
        with db:
            return db.insert(
                self,
                Record(data={"channel_uuid": channel_uuid, "user_uuid": user_uuid, "role": role}),
            )

    def list_for_user(self, user_uuid: str) -> list[dict[str, Any]]:
        db = Database()
        with db:
            return (
                db.execute(
                    f"""
                    SELECT c.* FROM public.channels c
                    INNER JOIN {self.fully_qualified_name} m ON m.channel_uuid = c.uuid
                    WHERE m.user_uuid = %s
                    ORDER BY c.created_at DESC
                    """,
                    params=(user_uuid,),
                    fetch=True,
                )
                or []
            )

    def find_direct_channel(self, user_a: str, user_b: str) -> dict[str, Any] | None:
        db = Database()
        with db:
            result = db.execute(
                f"""
                SELECT c.* FROM public.channels c
                INNER JOIN {self.fully_qualified_name} m ON m.channel_uuid = c.uuid
                WHERE m.user_uuid IN (%s, %s)
                GROUP BY c.uuid
                HAVING COUNT(DISTINCT m.user_uuid) = 2
                   AND COUNT(*) = 2
                LIMIT 1
                """,
                params=(user_a, user_b),
                fetch=True,
            )
        return result[0] if result else None

    def get_membership(self, channel_uuid: str, user_uuid: str) -> dict[str, Any] | None:
        db = Database()
        with db:
            result = db.execute(
                f"""
                SELECT * FROM {self.fully_qualified_name}
                WHERE channel_uuid = %s AND user_uuid = %s
                """,
                params=(channel_uuid, user_uuid),
                fetch=True,
            )
        return result[0] if result else None

    def list_for_channel(self, channel_uuid: str) -> list[dict[str, Any]]:
        db = Database()
        with db:
            return (
                db.execute(
                    f"""
                    SELECT m.user_uuid, m.role, m.created_at,
                           u.display_name, u.email
                    FROM {self.fully_qualified_name} m
                    INNER JOIN public.user_login u ON u.uuid = m.user_uuid
                    WHERE m.channel_uuid = %s
                    ORDER BY m.created_at ASC
                    """,
                    params=(channel_uuid,),
                    fetch=True,
                )
                or []
            )

    def count_owners(self, channel_uuid: str) -> int:
        db = Database()
        with db:
            result = db.execute(
                f"""
                SELECT COUNT(*) AS count FROM {self.fully_qualified_name}
                WHERE channel_uuid = %s AND role = 'owner'
                """,
                params=(channel_uuid,),
                fetch=True,
            )
        return int(result[0]["count"]) if result else 0

    def remove_member(self, channel_uuid: str, user_uuid: str) -> bool:
        db = Database()
        with db:
            result = db.execute(
                f"""
                DELETE FROM {self.fully_qualified_name}
                WHERE channel_uuid = %s AND user_uuid = %s
                RETURNING uuid
                """,
                params=(channel_uuid, user_uuid),
                fetch=True,
            )
        return bool(result)


class VoiceMessageTable(Table):
    name: str = "voice_messages"
    columns: list[Column] = [
        Column(name="uuid", column_type=ColumnType.UUID, primary_key=True, default="gen_random_uuid()"),
        Column(name="channel_uuid", column_type=ColumnType.UUID, nullable=False),
        Column(name="sender_uuid", column_type=ColumnType.UUID, nullable=False),
        Column(name="minio_key", column_type=ColumnType.TEXT, nullable=True),
        Column(name="duration_ms", column_type=ColumnType.INTEGER, nullable=True),
        Column(name="expires_at", column_type=ColumnType.TIMESTAMPTZ, nullable=True),
        Column(name="storage_tier", column_type=ColumnType.TEXT, nullable=False, default="'hot'"),
        Column(name="audio_codec", column_type=ColumnType.TEXT, nullable=True, default="'opus'"),
        Column(name="bitrate_kbps", column_type=ColumnType.INTEGER, nullable=True, default="64"),
        Column(name="livekit_egress_id", column_type=ColumnType.TEXT, nullable=True),
        Column(name="status", column_type=ColumnType.TEXT, nullable=False, default="'recording'"),
        Column(name="created_at", column_type=ColumnType.TIMESTAMPTZ, default="now()"),
        Column(name="updated_at", column_type=ColumnType.TIMESTAMPTZ, default="now()"),
    ]
    indexes: list[Index] = [
        Index(name="idx_voice_messages_channel", columns=["channel_uuid"]),
        Index(name="idx_voice_messages_expires", columns=["expires_at"]),
        Index(name="idx_voice_messages_status", columns=["status"]),
    ]

    def create(self, channel_uuid: str, sender_uuid: str) -> dict[str, Any] | None:
        db = Database()
        with db:
            return db.insert(
                self,
                Record(data={"channel_uuid": channel_uuid, "sender_uuid": sender_uuid, "status": "recording"}),
            )

    def get_by_uuid(self, uuid: str) -> dict[str, Any] | None:
        db = Database()
        with db:
            result = db.execute(
                f"SELECT * FROM {self.fully_qualified_name} WHERE uuid = %s",
                params=(uuid,),
                fetch=True,
            )
        return result[0] if result else None

    def list_for_channel(self, channel_uuid: str, limit: int = 50) -> list[dict[str, Any]]:
        db = Database()
        with db:
            return (
                db.execute(
                    f"""
                    SELECT * FROM {self.fully_qualified_name}
                    WHERE channel_uuid = %s
                    ORDER BY created_at DESC
                    LIMIT %s
                    """,
                    params=(channel_uuid, limit),
                    fetch=True,
                )
                or []
            )

    def update_recording(
        self,
        uuid: str,
        minio_key: str,
        duration_ms: int,
        expires_at: str,
        egress_id: str | None = None,
    ) -> dict[str, Any] | None:
        db = Database()
        with db:
            result = db.execute(
                f"""
                UPDATE {self.fully_qualified_name}
                SET minio_key = %s, duration_ms = %s, expires_at = %s,
                    livekit_egress_id = %s, status = 'processing', updated_at = now()
                WHERE uuid = %s
                RETURNING *
                """,
                params=(minio_key, duration_ms, expires_at, egress_id, uuid),
                fetch=True,
            )
        return result[0] if result else None

    def mark_ready(self, uuid: str) -> None:
        db = Database()
        with db:
            db.execute(
                f"UPDATE {self.fully_qualified_name} SET status = 'ready', updated_at = now() WHERE uuid = %s",
                params=(uuid,),
            )

    def mark_expired(self, uuid: str) -> None:
        db = Database()
        with db:
            db.execute(
                f"""
                UPDATE {self.fully_qualified_name}
                SET status = 'expired', minio_key = NULL, updated_at = now()
                WHERE uuid = %s
                """,
                params=(uuid,),
            )

    def list_expired(self) -> list[dict[str, Any]]:
        db = Database()
        with db:
            return (
                db.execute(
                    f"""
                    SELECT * FROM {self.fully_qualified_name}
                    WHERE expires_at < now() AND status != 'expired' AND minio_key IS NOT NULL
                    """,
                    fetch=True,
                )
                or []
            )


class TranscriptTable(Table):
    name: str = "transcripts"
    columns: list[Column] = [
        Column(name="uuid", column_type=ColumnType.UUID, primary_key=True, default="gen_random_uuid()"),
        Column(name="message_uuid", column_type=ColumnType.UUID, nullable=False),
        Column(name="source_language", column_type=ColumnType.TEXT, nullable=False),
        Column(name="text", column_type=ColumnType.TEXT, nullable=False),
        Column(name="model_name", column_type=ColumnType.TEXT, nullable=False),
        Column(name="created_at", column_type=ColumnType.TIMESTAMPTZ, default="now()"),
    ]
    indexes: list[Index] = [
        Index(name="idx_transcripts_message", columns=["message_uuid"], unique=True),
    ]

    def get_by_message(self, message_uuid: str) -> dict[str, Any] | None:
        db = Database()
        with db:
            result = db.execute(
                f"SELECT * FROM {self.fully_qualified_name} WHERE message_uuid = %s",
                params=(message_uuid,),
                fetch=True,
            )
        return result[0] if result else None

    def create(self, message_uuid: str, source_language: str, text: str, model_name: str) -> dict[str, Any] | None:
        db = Database()
        with db:
            return db.insert(
                self,
                Record(
                    data={
                        "message_uuid": message_uuid,
                        "source_language": source_language,
                        "text": text,
                        "model_name": model_name,
                    }
                ),
            )


class TranslationTable(Table):
    name: str = "translations"
    columns: list[Column] = [
        Column(name="uuid", column_type=ColumnType.UUID, primary_key=True, default="gen_random_uuid()"),
        Column(name="message_uuid", column_type=ColumnType.UUID, nullable=False),
        Column(name="target_language", column_type=ColumnType.TEXT, nullable=False),
        Column(name="text", column_type=ColumnType.TEXT, nullable=False),
        Column(name="model_name", column_type=ColumnType.TEXT, nullable=False),
        Column(name="created_at", column_type=ColumnType.TIMESTAMPTZ, default="now()"),
    ]
    indexes: list[Index] = [
        Index(name="idx_translations_message_lang", columns=["message_uuid", "target_language"], unique=True),
    ]

    def get_by_message(self, message_uuid: str, target_language: str) -> dict[str, Any] | None:
        db = Database()
        with db:
            result = db.execute(
                f"""
                SELECT * FROM {self.fully_qualified_name}
                WHERE message_uuid = %s AND target_language = %s
                """,
                params=(message_uuid, target_language),
                fetch=True,
            )
        return result[0] if result else None

    def create(self, message_uuid: str, target_language: str, text: str, model_name: str) -> dict[str, Any] | None:
        db = Database()
        with db:
            return db.insert(
                self,
                Record(
                    data={
                        "message_uuid": message_uuid,
                        "target_language": target_language,
                        "text": text,
                        "model_name": model_name,
                    }
                ),
            )
