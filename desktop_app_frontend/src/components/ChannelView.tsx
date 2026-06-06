import { useCallback, useEffect, useState } from "react";
import { useLiveKitPtt } from "@/hooks/use-livekit-ptt";
import { Button } from "@/components/ui/button";
import { MessageList } from "@/components/MessageList";
import { ChannelMembersPanel } from "@/components/channel/ChannelMembersPanel";
import { channelsApi, type Channel, type VoiceMessage } from "@/api/channels";
import { Mic, Radio, Users } from "lucide-react";

function formatTalkingStatus(names: string[]): string | null {
  if (names.length === 0) return null;
  if (names.length === 1) return `${names[0]} is talking...`;
  if (names.length === 2) return `${names[0]} and ${names[1]} are talking...`;
  return `${names.slice(0, -1).join(", ")} and ${names[names.length - 1]} are talking...`;
}

interface ChannelViewProps {
  channel: Channel;
  currentUserUuid: string;
}

export function ChannelView({ channel, currentUserUuid }: ChannelViewProps) {
  const [messages, setMessages] = useState<VoiceMessage[]>([]);
  const [showMembers, setShowMembers] = useState(false);
  const [memberCount, setMemberCount] = useState<number | null>(null);
  const isDirect = channel.description === "direct";
  const { connected, isTransmitting, activeSpeakers, error, startPtt, stopPtt } = useLiveKitPtt(
    channel.uuid,
  );

  const refreshMessages = useCallback(async () => {
    const data = await channelsApi.getMessages(channel.uuid);
    setMessages(data);
  }, [channel.uuid]);

  const refreshMemberCount = useCallback(async () => {
    if (isDirect) return;
    try {
      const members = await channelsApi.listMembers(channel.uuid);
      setMemberCount(members.length);
    } catch {
      setMemberCount(null);
    }
  }, [channel.uuid, isDirect]);

  useEffect(() => {
    refreshMessages();
    const interval = setInterval(refreshMessages, 5000);
    return () => clearInterval(interval);
  }, [refreshMessages]);

  useEffect(() => {
    refreshMemberCount();
  }, [refreshMemberCount, showMembers]);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.code === "Space" && !e.repeat && document.activeElement?.tagName !== "INPUT") {
        e.preventDefault();
        startPtt();
      }
    };
    const onKeyUp = (e: KeyboardEvent) => {
      if (e.code === "Space") {
        e.preventDefault();
        stopPtt();
      }
    };
    window.addEventListener("keydown", onKeyDown);
    window.addEventListener("keyup", onKeyUp);
    return () => {
      window.removeEventListener("keydown", onKeyDown);
      window.removeEventListener("keyup", onKeyUp);
    };
  }, [startPtt, stopPtt]);

  const talkingStatus = formatTalkingStatus(activeSpeakers.map((s) => s.name));

  return (
    <div className="flex flex-col h-full">
      <div className="border-b border-[hsl(var(--border))] p-4 flex items-center justify-between">
        <div>
          <h2 className="font-semibold text-lg">{channel.name}</h2>
          <p className="text-xs text-[hsl(var(--muted-foreground))] flex items-center gap-1">
            <Radio className={`w-3 h-3 ${connected ? "text-[hsl(var(--success))]" : "text-[hsl(var(--destructive))]"}`} />
            {connected ? "Connected" : "Connecting..."}
          </p>
        </div>
        <div className="flex items-center gap-3">
          {!isDirect && (
            <Button variant="outline" className="h-8 gap-2" onClick={() => setShowMembers(true)}>
              <Users className="w-4 h-4" />
              {memberCount !== null ? `${memberCount} members` : "Members"}
            </Button>
          )}
        </div>
      </div>

      {talkingStatus && (
        <div className="border-b border-[hsl(var(--border))] bg-[hsl(var(--success))]/10 px-4 py-2.5 flex items-center justify-center gap-2 text-sm font-medium text-[hsl(var(--success))]">
          <Mic className="w-4 h-4" />
          {talkingStatus}
        </div>
      )}

      {error && <div className="bg-[hsl(var(--destructive))]/10 text-[hsl(var(--destructive))] p-2 text-sm">{error}</div>}

      <MessageList messages={messages} onRefresh={refreshMessages} />

      <div className="border-t border-[hsl(var(--border))] p-6 flex flex-col items-center gap-3">
        <Button
          variant={isTransmitting ? "pttActive" : "ptt"}
          size="ptt"
          onMouseDown={startPtt}
          onMouseUp={stopPtt}
          onMouseLeave={isTransmitting ? stopPtt : undefined}
          onTouchStart={(e) => {
            e.preventDefault();
            startPtt();
          }}
          onTouchEnd={(e) => {
            e.preventDefault();
            stopPtt();
          }}
        >
          <Mic className="w-8 h-8" />
        </Button>
        <p className="text-xs text-[hsl(var(--muted-foreground))]">Hold Space or press button to talk</p>
      </div>

      {showMembers && (
        <div className="fixed inset-0 z-50 flex justify-end bg-black/30">
          <div className="h-full w-full max-w-md border-l border-[hsl(var(--border))] bg-[hsl(var(--card))] p-5 overflow-y-auto">
            <div className="flex items-center justify-between mb-4">
              <h3 className="text-lg font-semibold">Channel members</h3>
              <Button variant="outline" className="h-8" onClick={() => setShowMembers(false)}>
                Close
              </Button>
            </div>
            <ChannelMembersPanel
              channel={channel}
              currentUserUuid={currentUserUuid}
            />
          </div>
        </div>
      )}
    </div>
  );
}
