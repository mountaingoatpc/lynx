
from api_service.auth import create_token, decode_token, hash_password, verify_password


def test_hash_and_verify_password():
    hashed = hash_password("testpassword123")
    assert verify_password("testpassword123", hashed)
    assert not verify_password("wrongpassword", hashed)


def test_create_and_decode_token():
    token = create_token("user-uuid-123", "test@example.com")
    payload = decode_token(token)
    assert payload["sub"] == "user-uuid-123"
    assert payload["email"] == "test@example.com"
