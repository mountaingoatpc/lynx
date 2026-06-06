import uuid

from tests.conftest import auth_header


def test_register_requires_matching_passwords(client):
    suffix = uuid.uuid4().hex[:8]
    response = client.post(
        "/auth/register",
        json={
            "email": f"new-{suffix}@example.com",
            "first_name": "Jane",
            "last_name": "Doe",
            "username": f"jane_{suffix}",
            "password": "password123",
            "password_confirm": "different123",
        },
    )
    assert response.status_code == 422


def test_register_success(client):
    suffix = uuid.uuid4().hex[:8]
    response = client.post(
        "/auth/register",
        json={
            "email": f"new-{suffix}@example.com",
            "first_name": "Jane",
            "last_name": "Doe",
            "username": f"jane_{suffix}",
            "password": "password123",
            "password_confirm": "password123",
        },
    )
    assert response.status_code == 200
    body = response.json()
    assert body["user"]["first_name"] == "Jane"
    assert body["user"]["last_name"] == "Doe"
    assert body["user"]["username"] == f"jane_{suffix}"
    assert body["user"]["display_name"] == "Jane Doe"


def test_register_rejects_duplicate_username(client, user_factory):
    _, _ = user_factory.create(username="taken_user")
    suffix = uuid.uuid4().hex[:8]
    response = client.post(
        "/auth/register",
        json={
            "email": f"other-{suffix}@example.com",
            "first_name": "Other",
            "last_name": "User",
            "username": "taken_user",
            "password": "password123",
            "password_confirm": "password123",
        },
    )
    assert response.status_code == 409


def test_auth_me_returns_profile_fields(client, user_factory):
    user, token = user_factory.create(first_name="Pat", last_name="Lee", username="pat_lee")
    response = client.get("/auth/me", headers=auth_header(token))
    assert response.status_code == 200
    body = response.json()
    assert body["first_name"] == "Pat"
    assert body["last_name"] == "Lee"
    assert body["username"] == "pat_lee"
    assert body["uuid"] == str(user["uuid"])
