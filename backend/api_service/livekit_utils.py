import logging

from livekit import api

from api_service.settings import settings
from api_service.tables import ChannelMemberTable, ChannelTable

logger = logging.getLogger(__name__)


def channel_room_name(channel_uuid: str) -> str:
    return f"channel-{channel_uuid}"


def create_livekit_token(user_uuid: str, display_name: str, channel_uuid: str) -> str:
    member_table = ChannelMemberTable()
    channel = ChannelTable().get_by_uuid(channel_uuid)
    if channel is None:
        raise ValueError("Channel not found")
    if not member_table.is_member(channel_uuid, user_uuid):
        raise ValueError("Not a channel member")

    room_name = channel_room_name(channel_uuid)
    token = (
        api.AccessToken(settings.livekit_api_key, settings.livekit_api_secret)
        .with_identity(user_uuid)
        .with_name(display_name)
        .with_grants(
            api.VideoGrants(
                room_join=True,
                room=room_name,
                can_publish=True,
                can_subscribe=True,
                can_publish_data=True,
            )
        )
    )
    return token.to_jwt()


def public_livekit_url() -> str:
    public = settings.public_url.rstrip("/")
    if public.startswith("https://"):
        return public.replace("https://", "wss://") + "/livekit"
    if public.startswith("http://"):
        return public.replace("http://", "ws://") + "/livekit"
    return settings.livekit_url
