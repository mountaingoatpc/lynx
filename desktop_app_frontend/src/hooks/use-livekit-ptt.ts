import {
  ConnectionState,
  Room,
  RoomEvent,
  Track,
  type LocalAudioTrack,
  type RemoteParticipant,
} from "livekit-client";
import { useCallback, useEffect, useRef, useState } from "react";
import { getAuthToken } from "@/api/client";
import { channelsApi } from "@/api/channels";
import { getEffectiveLivekitUrl } from "@/config";

export interface PttSpeaker {
  identity: string;
  name: string;
}

export function useLiveKitPtt(channelId: string | null) {
  const roomRef = useRef<Room | null>(null);
  const localTrackRef = useRef<LocalAudioTrack | null>(null);
  const mediaRecorderRef = useRef<MediaRecorder | null>(null);
  const chunksRef = useRef<Blob[]>([]);
  const messageUuidRef = useRef<string | null>(null);
  const startTimeRef = useRef<number>(0);

  const [connected, setConnected] = useState(false);
  const [isTransmitting, setIsTransmitting] = useState(false);
  const [activeSpeakers, setActiveSpeakers] = useState<PttSpeaker[]>([]);
  const [error, setError] = useState<string | null>(null);

  const connect = useCallback(async () => {
    if (!channelId || !getAuthToken()) return;
    setError(null);
    try {
      const { token } = await channelsApi.getLiveKitToken(channelId);
      const room = new Room({ adaptiveStream: true, dynacast: true });
      roomRef.current = room;

      room.on(RoomEvent.ConnectionStateChanged, (state: ConnectionState) => {
        setConnected(state === ConnectionState.Connected);
      });

      room.on(RoomEvent.DataReceived, (payload, participant) => {
        try {
          const msg = JSON.parse(new TextDecoder().decode(payload));
          if (msg.type === "ptt_start" && participant) {
            setActiveSpeakers((prev) => {
              const identity = participant.identity;
              if (prev.some((s) => s.identity === identity)) return prev;
              return [...prev, { identity, name: participant.name || identity }];
            });
          } else if (msg.type === "ptt_end" && participant) {
            setActiveSpeakers((prev) => prev.filter((s) => s.identity !== participant.identity));
          }
        } catch {
          /* ignore non-json */
        }
      });

      room.on(RoomEvent.TrackSubscribed, (track, _pub, participant: RemoteParticipant) => {
        if (track.kind === Track.Kind.Audio) {
          const el = track.attach();
          el.id = `audio-${participant.identity}`;
          document.body.appendChild(el);
          setActiveSpeakers((prev) => {
            if (prev.some((s) => s.identity === participant.identity)) return prev;
            return [...prev, { identity: participant.identity, name: participant.name || participant.identity }];
          });
        }
      });

      room.on(RoomEvent.TrackUnsubscribed, (track, _pub, participant) => {
        track.detach().forEach((el) => el.remove());
        setActiveSpeakers((prev) => prev.filter((s) => s.identity !== participant.identity));
      });

      await room.connect(getEffectiveLivekitUrl(), token);
      await room.localParticipant.setMicrophoneEnabled(false);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to connect to voice room");
    }
  }, [channelId]);

  const disconnect = useCallback(async () => {
    if (roomRef.current) {
      await roomRef.current.disconnect();
      roomRef.current = null;
    }
    setConnected(false);
    setActiveSpeakers([]);
  }, []);

  useEffect(() => {
    connect();
    return () => {
      disconnect();
    };
  }, [connect, disconnect]);

  const startPtt = useCallback(async () => {
    const room = roomRef.current;
    if (!room || !channelId || isTransmitting) return;

    try {
      const message = await channelsApi.startRecording(channelId);
      messageUuidRef.current = message.uuid;
      startTimeRef.current = Date.now();
      chunksRef.current = [];

      await room.localParticipant.setMicrophoneEnabled(true);
      const pub = room.localParticipant.getTrackPublication(Track.Source.Microphone);
      if (pub?.track) {
        localTrackRef.current = pub.track as LocalAudioTrack;
        const stream = new MediaStream([pub.track.mediaStreamTrack]);
        const recorder = new MediaRecorder(stream, { mimeType: "audio/webm;codecs=opus" });
        recorder.ondataavailable = (e) => {
          if (e.data.size > 0) chunksRef.current.push(e.data);
        };
        recorder.start(250);
        mediaRecorderRef.current = recorder;
      }

      const payload = new TextEncoder().encode(JSON.stringify({ type: "ptt_start" }));
      await room.localParticipant.publishData(payload, { reliable: true });
      setActiveSpeakers((prev) => {
        const identity = room.localParticipant.identity;
        if (prev.some((s) => s.identity === identity)) return prev;
        return [
          ...prev,
          { identity, name: room.localParticipant.name || identity },
        ];
      });
      setIsTransmitting(true);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to start PTT");
    }
  }, [channelId, isTransmitting]);

  const stopPtt = useCallback(async () => {
    const room = roomRef.current;
    if (!room || !channelId || !isTransmitting) return;

    try {
      await room.localParticipant.setMicrophoneEnabled(false);
      const payload = new TextEncoder().encode(JSON.stringify({ type: "ptt_end" }));
      await room.localParticipant.publishData(payload, { reliable: true });
      setIsTransmitting(false);
      setActiveSpeakers((prev) => prev.filter((s) => s.identity !== room.localParticipant.identity));

      const recorder = mediaRecorderRef.current;
      if (recorder && recorder.state !== "inactive") {
        await new Promise<void>((resolve) => {
          recorder.onstop = () => resolve();
          recorder.stop();
        });
      }

      const messageUuid = messageUuidRef.current;
      if (messageUuid && chunksRef.current.length > 0) {
        const blob = new Blob(chunksRef.current, { type: "audio/webm" });
        const buffer = await blob.arrayBuffer();
        const base64 = btoa(String.fromCharCode(...new Uint8Array(buffer)));
        const durationMs = Date.now() - startTimeRef.current;
        await channelsApi.finalizeRecording(channelId, messageUuid, base64, durationMs);
      }

      messageUuidRef.current = null;
      chunksRef.current = [];
      mediaRecorderRef.current = null;
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to stop PTT");
    }
  }, [channelId, isTransmitting]);

  return {
    connected,
    isTransmitting,
    activeSpeakers,
    error,
    startPtt,
    stopPtt,
    reconnect: connect,
  };
}
