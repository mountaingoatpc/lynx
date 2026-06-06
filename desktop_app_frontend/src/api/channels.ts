import { fetchApi } from "./client";
import { getEffectiveApiUrl } from "@/config";

export interface Channel {
  uuid: string;
  name: string;
  description: string | null;
  created_by: string;
  default_language: string;
  created_at: string;
}

export interface Transcript {
  source_language: string;
  text: string;
}

export interface Translation {
  target_language: string;
  text: string;
}

export interface VoiceMessage {
  uuid: string;
  channel_uuid: string;
  sender_uuid: string;
  duration_ms: number | null;
  status: string;
  audio_url: string | null;
  audio_expired: boolean;
  expires_at: string | null;
  transcript: Transcript | null;
  translation: Translation | null;
  created_at: string;
}

export interface LiveKitToken {
  token: string;
  url: string;
  room_name: string;
}

export interface ChannelMember {
  user_uuid: string;
  display_name: string;
  email: string;
  role: string;
  joined_at: string;
}

export interface CreateChannelOptions {
  description?: string;
  memberUuids?: string[];
}

export const channelsApi = {
  async list(): Promise<Channel[]> {
    return fetchApi<Channel[]>("/channels");
  },

  async create(name: string, options: CreateChannelOptions = {}): Promise<Channel> {
    return fetchApi<Channel>("/channels", {
      method: "POST",
      body: JSON.stringify({
        name,
        description: options.description,
        member_uuids: options.memberUuids ?? [],
      }),
    });
  },

  async listMembers(channelId: string): Promise<ChannelMember[]> {
    return fetchApi<ChannelMember[]>(`/channels/${channelId}/members`);
  },

  async inviteMembers(channelId: string, userUuids: string[]): Promise<ChannelMember[]> {
    return fetchApi<ChannelMember[]>(`/channels/${channelId}/members`, {
      method: "POST",
      body: JSON.stringify({ user_uuids: userUuids }),
    });
  },

  async removeMember(channelId: string, userUuid: string): Promise<void> {
    await fetchApi<void>(`/channels/${channelId}/members/${userUuid}`, { method: "DELETE" });
  },

  async join(channelId: string): Promise<Channel> {
    return fetchApi<Channel>(`/channels/${channelId}/join`, { method: "POST" });
  },

  async getMessages(channelId: string): Promise<VoiceMessage[]> {
    return fetchApi<VoiceMessage[]>(`/channels/${channelId}/messages`);
  },

  async getLiveKitToken(channelId: string): Promise<LiveKitToken> {
    return fetchApi<LiveKitToken>(`/channels/${channelId}/livekit-token`, { method: "POST" });
  },

  async startRecording(channelId: string): Promise<VoiceMessage> {
    return fetchApi<VoiceMessage>(`/channels/${channelId}/messages/start`, { method: "POST" });
  },

  async finalizeRecording(
    channelId: string,
    messageUuid: string,
    audioBase64: string,
    durationMs: number,
  ): Promise<VoiceMessage> {
    return fetchApi<VoiceMessage>(`/channels/${channelId}/messages/finalize`, {
      method: "POST",
      body: JSON.stringify({
        message_uuid: messageUuid,
        audio_base64: audioBase64,
        duration_ms: durationMs,
      }),
    });
  },

  getAudioUrl(relativeUrl: string): string {
    if (relativeUrl.startsWith("http")) return relativeUrl;
    return `${getEffectiveApiUrl()}${relativeUrl}`;
  },
};
