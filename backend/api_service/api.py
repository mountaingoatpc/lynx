import base64
import logging
from contextlib import asynccontextmanager
from datetime import datetime, timedelta, timezone

from fastapi import Depends, FastAPI, HTTPException, status
from fastapi.middleware.cors import CORSMiddleware

from api_service.api_schemas import (
    AuthResponse,
    ChannelMemberResponse,
    ChannelResponse,
    CreateChannelRequest,
    DirectChannelRequest,
    FinalizeRecordingRequest,
    InviteMembersRequest,
    LiveKitTokenResponse,
    LoginRequest,
    RegisterRequest,
    TranscriptResponse,
    TranslationResponse,
    UserResponse,
    VoiceMessageResponse,
)
from api_service.auth import create_token, get_current_user, hash_password, verify_password
from api_service.livekit_utils import channel_room_name, create_livekit_token, public_livekit_url
from api_service.settings import settings
from api_service.tables import (
    ChannelMemberTable,
    ChannelTable,
    TranscriptTable,
    TranslationTable,
    UserLoginTable,
    VoiceMessageTable,
    display_name_for,
    livekit_name_for,
)
from lib.database.database import close_pool, warmup_pool
from lib.queue import job_queue
from lib.storage import storage_client

logger = logging.getLogger(__name__)
logging.basicConfig(level=logging.INFO)

user_table = UserLoginTable()
channel_table = ChannelTable()
member_table = ChannelMemberTable()
message_table = VoiceMessageTable()
transcript_table = TranscriptTable()
translation_table = TranslationTable()


@asynccontextmanager
async def lifespan(app: FastAPI):
    warmup_pool()
    try:
        storage_client.ensure_bucket()
    except Exception as exc:
        logger.warning("MinIO not available at startup: %s", exc)
    yield
    close_pool()


app = FastAPI(title="Lynx API", version="0.1.0", lifespan=lifespan, root_path=settings.root_path)

app.add_middleware(
    CORSMiddleware,
    allow_origins=[settings.frontend_url, "http://localhost:5173", "http://localhost:3000", "tauri://localhost"],
    allow_credentials=True,
    allow_methods=["GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"],
    allow_headers=["*"],
)


def _user_response(row: dict) -> UserResponse:
    return UserResponse(
        uuid=str(row["uuid"]),
        email=row["email"],
        first_name=row.get("first_name") or "",
        last_name=row.get("last_name") or "",
        username=row.get("username") or "",
        display_name=display_name_for(row),
    )


def _channel_response(row: dict) -> ChannelResponse:
    return ChannelResponse(
        uuid=str(row["uuid"]),
        name=row["name"],
        description=row.get("description"),
        created_by=str(row["created_by"]),
        default_language=row.get("default_language", "en"),
        created_at=row["created_at"].isoformat() if hasattr(row["created_at"], "isoformat") else str(row["created_at"]),
    )


def _is_direct_channel(channel: dict) -> bool:
    return channel.get("description") == "direct"


def _member_response(row: dict) -> ChannelMemberResponse:
    joined_at = row["created_at"]
    return ChannelMemberResponse(
        user_uuid=str(row["user_uuid"]),
        display_name=row["display_name"],
        email=row["email"],
        role=row["role"],
        joined_at=joined_at.isoformat() if hasattr(joined_at, "isoformat") else str(joined_at),
    )


def _require_member(channel_id: str, user_uuid: str) -> None:
    if not member_table.is_member(channel_id, user_uuid):
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Not a channel member")


def _require_owner(channel_id: str, user_uuid: str) -> None:
    membership = member_table.get_membership(channel_id, user_uuid)
    if not membership or membership["role"] != "owner":
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Channel owner required")


def _invite_members(channel_id: str, user_uuids: list[str], current_user_uuid: str) -> list[ChannelMemberResponse]:
    added: list[ChannelMemberResponse] = []
    seen: set[str] = set()
    for user_uuid in user_uuids:
        if user_uuid in seen or user_uuid == current_user_uuid:
            continue
        seen.add(user_uuid)
        if member_table.is_member(channel_id, user_uuid):
            continue
        if not user_table.get_by_uuid(user_uuid):
            raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail=f"User not found: {user_uuid}")
        member_table.add_member(channel_id, user_uuid, role="member")
        membership = member_table.get_membership(channel_id, user_uuid)
        if membership:
            profile = user_table.get_by_uuid(user_uuid)
            if profile:
                added.append(
                    _member_response(
                        {
                            "user_uuid": user_uuid,
                            "display_name": display_name_for(profile),
                            "email": profile["email"],
                            "role": membership["role"],
                            "created_at": membership["created_at"],
                        }
                    )
                )
    return added


def _message_response(row: dict, channel: dict | None = None) -> VoiceMessageResponse:
    now = datetime.now(timezone.utc)
    expires_at = row.get("expires_at")
    audio_expired = row.get("status") == "expired" or (
        expires_at is not None and expires_at < now and row.get("minio_key") is None
    )
    audio_url = None
    if row.get("minio_key") and not audio_expired and row.get("status") != "expired":
        if expires_at is None or expires_at > now:
            audio_url = f"/messages/{row['uuid']}/audio"

    transcript = transcript_table.get_by_message(str(row["uuid"]))
    transcript_resp = None
    if transcript:
        transcript_resp = TranscriptResponse(
            source_language=transcript["source_language"],
            text=transcript["text"],
        )

    translation_resp = None
    if channel and transcript:
        translation = translation_table.get_by_message(str(row["uuid"]), channel.get("default_language", "en"))
        if translation:
            translation_resp = TranslationResponse(
                target_language=translation["target_language"],
                text=translation["text"],
            )

    return VoiceMessageResponse(
        uuid=str(row["uuid"]),
        channel_uuid=str(row["channel_uuid"]),
        sender_uuid=str(row["sender_uuid"]),
        duration_ms=row.get("duration_ms"),
        status=row["status"],
        audio_url=audio_url,
        audio_expired=audio_expired or row.get("status") == "expired",
        expires_at=expires_at.isoformat() if expires_at and hasattr(expires_at, "isoformat") else None,
        transcript=transcript_resp,
        translation=translation_resp,
        created_at=row["created_at"].isoformat() if hasattr(row["created_at"], "isoformat") else str(row["created_at"]),
    )


@app.get("/health")
async def health_check():
    return {"message": "healthy"}


@app.post("/auth/register", response_model=AuthResponse)
async def register(request: RegisterRequest):
    if user_table.get_by_email(request.email):
        raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail="Email already registered")
    if user_table.get_by_username(request.username):
        raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail="Username already taken")
    user = user_table.create(
        email=request.email,
        password_hash=hash_password(request.password),
        first_name=request.first_name.strip(),
        last_name=request.last_name.strip(),
        username=request.username,
    )
    if not user:
        raise HTTPException(status_code=status.HTTP_500_INTERNAL_SERVER_ERROR, detail="Registration failed")
    token = create_token(str(user["uuid"]), user["email"])
    return AuthResponse(token=token, user=_user_response(user))


@app.post("/auth/login", response_model=AuthResponse)
async def login(request: LoginRequest):
    user = user_table.get_by_email(request.email)
    if not user or not verify_password(request.password, user["password_hash"]):
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Invalid credentials")
    token = create_token(str(user["uuid"]), user["email"])
    return AuthResponse(token=token, user=_user_response(user))


@app.get("/auth/me", response_model=UserResponse)
async def get_me(current_user: dict = Depends(get_current_user)):
    user = user_table.get_by_uuid(current_user["uuid"])
    if not user:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="User not found")
    return _user_response(user)


@app.get("/users", response_model=list[UserResponse])
async def list_users(current_user: dict = Depends(get_current_user)):
    return [
        _user_response(row)
        for row in user_table.list_all()
        if str(row["uuid"]) != current_user["uuid"]
    ]


@app.get("/users/search", response_model=list[UserResponse])
async def search_users(
    q: str,
    limit: int = 10,
    current_user: dict = Depends(get_current_user),
):
    if len(q.strip()) < 2:
        return []
    rows = user_table.search(q.strip(), exclude_uuid=current_user["uuid"], limit=min(limit, 20))
    return [_user_response(row) for row in rows]


@app.get("/channels", response_model=list[ChannelResponse])
async def list_channels(current_user: dict = Depends(get_current_user)):
    rows = member_table.list_for_user(current_user["uuid"])
    return [_channel_response(row) for row in rows]


@app.post("/channels", response_model=ChannelResponse, status_code=status.HTTP_201_CREATED)
async def create_channel(request: CreateChannelRequest, current_user: dict = Depends(get_current_user)):
    channel = channel_table.create(
        name=request.name,
        created_by=current_user["uuid"],
        description=request.description,
    )
    if not channel:
        raise HTTPException(status_code=status.HTTP_500_INTERNAL_SERVER_ERROR, detail="Failed to create channel")
    channel_id = str(channel["uuid"])
    member_table.add_member(channel_id, current_user["uuid"], role="owner")
    if request.member_uuids:
        _invite_members(channel_id, request.member_uuids, current_user["uuid"])
    return _channel_response(channel)


@app.post("/channels/direct", response_model=ChannelResponse, status_code=status.HTTP_201_CREATED)
async def get_or_create_direct_channel(
    request: DirectChannelRequest,
    current_user: dict = Depends(get_current_user),
):
    if request.user_uuid == current_user["uuid"]:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="Cannot message yourself")
    other_user = user_table.get_by_uuid(request.user_uuid)
    if not other_user:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="User not found")

    existing = member_table.find_direct_channel(current_user["uuid"], request.user_uuid)
    if existing:
        return _channel_response(existing)

    channel = channel_table.create(
        name=display_name_for(other_user),
        created_by=current_user["uuid"],
        description="direct",
    )
    if not channel:
        raise HTTPException(status_code=status.HTTP_500_INTERNAL_SERVER_ERROR, detail="Failed to create channel")
    member_table.add_member(str(channel["uuid"]), current_user["uuid"], role="owner")
    member_table.add_member(str(channel["uuid"]), request.user_uuid, role="member")
    return _channel_response(channel)


@app.post("/channels/{channel_id}/join", response_model=ChannelResponse)
async def join_channel(channel_id: str, current_user: dict = Depends(get_current_user)):
    channel = channel_table.get_by_uuid(channel_id)
    if not channel:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Channel not found")
    if not _is_direct_channel(channel):
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="This channel is invite-only",
        )
    member_table.add_member(channel_id, current_user["uuid"])
    return _channel_response(channel)


@app.get("/channels/{channel_id}/members", response_model=list[ChannelMemberResponse])
async def list_channel_members(channel_id: str, current_user: dict = Depends(get_current_user)):
    channel = channel_table.get_by_uuid(channel_id)
    if not channel:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Channel not found")
    _require_member(channel_id, current_user["uuid"])
    return [_member_response(row) for row in member_table.list_for_channel(channel_id)]


@app.post(
    "/channels/{channel_id}/members",
    response_model=list[ChannelMemberResponse],
    status_code=status.HTTP_201_CREATED,
)
async def invite_channel_members(
    channel_id: str,
    request: InviteMembersRequest,
    current_user: dict = Depends(get_current_user),
):
    channel = channel_table.get_by_uuid(channel_id)
    if not channel:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Channel not found")
    if _is_direct_channel(channel):
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Cannot invite users to a direct message",
        )
    _require_owner(channel_id, current_user["uuid"])
    return _invite_members(channel_id, request.user_uuids, current_user["uuid"])


@app.delete("/channels/{channel_id}/members/{user_uuid}", status_code=status.HTTP_204_NO_CONTENT)
async def remove_channel_member(
    channel_id: str,
    user_uuid: str,
    current_user: dict = Depends(get_current_user),
):
    channel = channel_table.get_by_uuid(channel_id)
    if not channel:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Channel not found")
    if _is_direct_channel(channel):
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Cannot remove members from a direct message",
        )
    _require_owner(channel_id, current_user["uuid"])
    membership = member_table.get_membership(channel_id, user_uuid)
    if not membership:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Member not found")
    if membership["role"] == "owner" and member_table.count_owners(channel_id) <= 1:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Cannot remove the last channel owner",
        )
    if not member_table.remove_member(channel_id, user_uuid):
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Member not found")


@app.get("/channels/{channel_id}/messages", response_model=list[VoiceMessageResponse])
async def list_messages(channel_id: str, current_user: dict = Depends(get_current_user)):
    channel = channel_table.get_by_uuid(channel_id)
    if not channel:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Channel not found")
    if not member_table.is_member(channel_id, current_user["uuid"]):
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Not a channel member")
    rows = message_table.list_for_channel(channel_id)
    return [_message_response(row, channel) for row in rows]


@app.post("/channels/{channel_id}/livekit-token", response_model=LiveKitTokenResponse)
async def get_livekit_token(channel_id: str, current_user: dict = Depends(get_current_user)):
    user = user_table.get_by_uuid(current_user["uuid"])
    if not user:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="User not found")
    try:
        token = create_livekit_token(current_user["uuid"], livekit_name_for(user), channel_id)
    except ValueError as exc:
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail=str(exc)) from exc
    return LiveKitTokenResponse(
        token=token,
        url=public_livekit_url(),
        room_name=channel_room_name(channel_id),
    )


@app.post(
    "/channels/{channel_id}/messages/start",
    response_model=VoiceMessageResponse,
    status_code=status.HTTP_201_CREATED,
)
async def start_recording(channel_id: str, current_user: dict = Depends(get_current_user)):
    channel = channel_table.get_by_uuid(channel_id)
    if not channel:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Channel not found")
    if not member_table.is_member(channel_id, current_user["uuid"]):
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Not a channel member")
    message = message_table.create(channel_id, current_user["uuid"])
    if not message:
        raise HTTPException(status_code=status.HTTP_500_INTERNAL_SERVER_ERROR, detail="Failed to start recording")
    return _message_response(message, channel)


@app.post("/channels/{channel_id}/messages/finalize", response_model=VoiceMessageResponse)
async def finalize_recording(
    channel_id: str,
    request: FinalizeRecordingRequest,
    current_user: dict = Depends(get_current_user),
):
    channel = channel_table.get_by_uuid(channel_id)
    if not channel:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Channel not found")
    if not member_table.is_member(channel_id, current_user["uuid"]):
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Not a channel member")

    message = message_table.get_by_uuid(request.message_uuid)
    if not message or str(message["channel_uuid"]) != channel_id:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Message not found")
    if str(message["sender_uuid"]) != current_user["uuid"]:
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Not message owner")

    try:
        audio_bytes = base64.b64decode(request.audio_base64)
    except Exception as exc:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="Invalid audio data") from exc

    object_key = f"{channel_id}/{request.message_uuid}.webm"
    storage_client.upload_bytes(object_key, audio_bytes, content_type="audio/webm")

    expires_at = datetime.now(timezone.utc) + timedelta(hours=settings.audio_retention_hours)
    updated = message_table.update_recording(
        request.message_uuid,
        minio_key=object_key,
        duration_ms=request.duration_ms,
        expires_at=expires_at.isoformat(),
    )
    if not updated:
        raise HTTPException(status_code=status.HTTP_500_INTERNAL_SERVER_ERROR, detail="Failed to update message")

    job_queue.enqueue(
        {
            "message_uuid": request.message_uuid,
            "minio_key": object_key,
            "target_language": channel.get("default_language", "en"),
        }
    )

    return _message_response(updated, channel)


@app.get("/messages/{message_id}/audio")
async def get_message_audio(message_id: str, current_user: dict = Depends(get_current_user)):
    message = message_table.get_by_uuid(message_id)
    if not message:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Message not found")
    if not member_table.is_member(str(message["channel_uuid"]), current_user["uuid"]):
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Not a channel member")

    if message.get("status") == "expired" or not message.get("minio_key"):
        raise HTTPException(status_code=status.HTTP_410_GONE, detail="Audio expired")

    expires_at = message.get("expires_at")
    if expires_at and expires_at < datetime.now(timezone.utc):
        raise HTTPException(status_code=status.HTTP_410_GONE, detail="Audio expired")

    from fastapi.responses import RedirectResponse

    url = storage_client.get_presigned_url(message["minio_key"])
    return RedirectResponse(url=url)


@app.post("/webhooks/livekit")
async def livekit_webhook(payload: dict):
    logger.info("LiveKit webhook received: %s", payload.get("event"))
    return {"status": "ok"}


if __name__ == "__main__":
    import uvicorn

    uvicorn.run("api_service.api:app", host=settings.api_host, port=settings.api_port, reload=True)
