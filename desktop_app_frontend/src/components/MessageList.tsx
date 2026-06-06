import { useEffect, useRef } from "react";
import { getAuthToken } from "@/api/client";
import { channelsApi, type VoiceMessage } from "@/api/channels";
import { Button } from "@/components/ui/button";
import { Play } from "lucide-react";

interface MessageListProps {
  messages: VoiceMessage[];
  onRefresh: () => void;
}

export function MessageList({ messages, onRefresh }: MessageListProps) {
  return (
    <div className="flex flex-col gap-3 overflow-y-auto flex-1 p-4">
      {messages.length === 0 && (
        <p className="text-[hsl(var(--muted-foreground))] text-center py-8">No voice messages yet. Hold PTT to talk.</p>
      )}
      {messages.map((msg) => (
        <MessageItem key={msg.uuid} message={msg} onRefresh={onRefresh} />
      ))}
    </div>
  );
}

function MessageItem({ message }: { message: VoiceMessage; onRefresh: () => void }) {
  const audioRef = useRef<HTMLAudioElement | null>(null);

  const playAudio = async () => {
    if (!message.audio_url || message.audio_expired) return;
    const url = channelsApi.getAudioUrl(message.audio_url);
    const token = getAuthToken();
    const response = await fetch(url, {
      headers: token ? { Authorization: `Bearer ${token}` } : {},
      redirect: "follow",
    });
    if (!response.ok) return;
    const blob = await response.blob();
    const objectUrl = URL.createObjectURL(blob);
    if (audioRef.current) {
      audioRef.current.pause();
    }
    const audio = new Audio(objectUrl);
    audioRef.current = audio;
    audio.play();
    audio.onended = () => URL.revokeObjectURL(objectUrl);
  };

  useEffect(() => {
    return () => {
      audioRef.current?.pause();
    };
  }, []);

  return (
    <div className="rounded-[var(--radius)] border border-[hsl(var(--border))] bg-[hsl(var(--card))] p-4">
      <div className="flex items-center justify-between mb-2">
        <span className="text-xs text-[hsl(var(--muted-foreground))]">
          {new Date(message.created_at).toLocaleString()}
          {message.duration_ms ? ` · ${(message.duration_ms / 1000).toFixed(1)}s` : ""}
        </span>
        {message.audio_url && !message.audio_expired ? (
          <Button variant="outline" size="default" onClick={playAudio}>
            <Play className="w-4 h-4" /> Replay
          </Button>
        ) : message.audio_expired ? (
          <span className="text-xs text-[hsl(var(--muted-foreground))]">Audio expired</span>
        ) : message.status === "processing" ? (
          <span className="text-xs text-[hsl(var(--muted-foreground))]">Processing...</span>
        ) : null}
      </div>
      {message.transcript && (
        <p className="text-sm">{message.transcript.text}</p>
      )}
      {message.translation && (
        <p className="text-sm text-[hsl(var(--muted-foreground))] mt-1 italic">
          [{message.translation.target_language}] {message.translation.text}
        </p>
      )}
    </div>
  );
}
