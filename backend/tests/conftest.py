import uuid

import pytest
from fastapi.testclient import TestClient

from api_service.api import app
from api_service.auth import create_token, hash_password
from api_service.tables import UserLoginTable
from lib.database.database import Database


@pytest.fixture
def client() -> TestClient:
    return TestClient(app)


@pytest.fixture
def user_factory():
    created_user_uuids: list[str] = []
    created_channel_uuids: list[str] = []
    user_table = UserLoginTable()

    class Factory:
        @staticmethod
        def create(
            display_name: str | None = None,
            *,
            first_name: str | None = None,
            last_name: str | None = None,
            username: str | None = None,
        ) -> tuple[dict, str]:
            suffix = uuid.uuid4().hex[:8]
            if first_name is None:
                name = display_name or f"User {suffix}"
                parts = name.split(" ", 1)
                first_name = parts[0]
                last_name = parts[1] if len(parts) > 1 else "Test"
            else:
                last_name = last_name or "Test"
            username = username or f"user_{suffix}"
            user = user_table.create(
                email=f"test-{suffix}@example.com",
                password_hash=hash_password("testpassword123"),
                first_name=first_name,
                last_name=last_name,
                username=username,
            )
            assert user is not None
            user_uuid = str(user["uuid"])
            created_user_uuids.append(user_uuid)
            token = create_token(user_uuid, user["email"])
            return user, token

        @staticmethod
        def track_channel(channel_uuid: str) -> None:
            created_channel_uuids.append(channel_uuid)

    factory = Factory()
    yield factory

    db = Database()
    with db:
        for channel_uuid in created_channel_uuids:
            db.execute(
                "DELETE FROM public.channel_members WHERE channel_uuid = %s",
                params=(channel_uuid,),
            )
            db.execute("DELETE FROM public.channels WHERE uuid = %s", params=(channel_uuid,))
        for user_uuid in created_user_uuids:
            db.execute(
                "DELETE FROM public.channel_members WHERE user_uuid = %s",
                params=(user_uuid,),
            )
            db.execute("DELETE FROM public.user_login WHERE uuid = %s", params=(user_uuid,))


def auth_header(token: str) -> dict[str, str]:
    return {"Authorization": f"Bearer {token}"}
