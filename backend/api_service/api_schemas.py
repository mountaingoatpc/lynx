from pydantic import BaseModel, EmailStr, Field, field_validator, model_validator
import re


USERNAME_PATTERN = re.compile(r"^[a-zA-Z0-9_]{3,30}$")


class RegisterRequest(BaseModel):
    email: EmailStr
    first_name: str = Field(min_length=1, max_length=50)
    last_name: str = Field(min_length=1, max_length=50)
    username: str = Field(min_length=3, max_length=30)
    password: str = Field(min_length=8)
    password_confirm: str = Field(min_length=8)

    @field_validator("username")
    @classmethod
    def validate_username(cls, value: str) -> str:
        normalized = value.strip().lower()
        if not USERNAME_PATTERN.match(normalized):
            raise ValueError("Username must be 3-30 characters: letters, numbers, underscore only")
        return normalized

    @model_validator(mode="after")
    def passwords_match(self) -> "RegisterRequest":
        if self.password != self.password_confirm:
            raise ValueError("Passwords do not match")
        return self


class LoginRequest(BaseModel):
    email: EmailStr
    password: str


class UserResponse(BaseModel):
    uuid: str
    email: str
    first_name: str
    last_name: str
    username: str
    display_name: str


class AuthResponse(BaseModel):
    token: str
    user: UserResponse


class CreateChannelRequest(BaseModel):
    name: str = Field(min_length=1, max_length=100)
    description: str | None = None
    member_uuids: list[str] = Field(default_factory=list)


class InviteMembersRequest(BaseModel):
    user_uuids: list[str] = Field(min_length=1)


class ChannelMemberResponse(BaseModel):
    user_uuid: str
    display_name: str
    email: str
    role: str
    joined_at: str


class DirectChannelRequest(BaseModel):
    user_uuid: str


class ChannelResponse(BaseModel):
    uuid: str
    name: str
    description: str | None
    created_by: str
    default_language: str
    created_at: str


class LiveKitTokenResponse(BaseModel):
    token: str
    url: str
    room_name: str


class StartRecordingRequest(BaseModel):
    duration_ms: int | None = None


class FinalizeRecordingRequest(BaseModel):
    message_uuid: str
    audio_base64: str
    duration_ms: int


class TranscriptResponse(BaseModel):
    source_language: str
    text: str


class TranslationResponse(BaseModel):
    target_language: str
    text: str


class VoiceMessageResponse(BaseModel):
    uuid: str
    channel_uuid: str
    sender_uuid: str
    duration_ms: int | None
    status: str
    audio_url: str | None = None
    audio_expired: bool = False
    expires_at: str | None = None
    transcript: TranscriptResponse | None = None
    translation: TranslationResponse | None = None
    created_at: str
