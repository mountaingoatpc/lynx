import { useCallback, useEffect, useState } from "react";
import { channelsApi, type Channel, type ChannelMember } from "@/api/channels";
import { type User } from "@/api/users";
import { UserSearchPicker } from "@/components/channel/UserSearchPicker";
import { Button } from "@/components/ui/button";

function initials(name: string): string {
  const parts = name.trim().split(/\s+/);
  if (parts.length >= 2) {
    return `${parts[0][0]}${parts[1][0]}`.toUpperCase();
  }
  return (name[0] ?? "?").toUpperCase();
}

interface ChannelMembersPanelProps {
  channel: Channel;
  currentUserUuid: string;
}

export function ChannelMembersPanel({ channel, currentUserUuid }: ChannelMembersPanelProps) {
  const [members, setMembers] = useState<ChannelMember[]>([]);
  const [selectedUsers, setSelectedUsers] = useState<User[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [inviting, setInviting] = useState(false);

  const currentMember = members.find((member) => member.user_uuid === currentUserUuid);
  const isOwner = currentMember?.role === "owner";

  const loadMembers = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const data = await channelsApi.listMembers(channel.uuid);
      setMembers(data);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to load members");
    } finally {
      setLoading(false);
    }
  }, [channel.uuid]);

  useEffect(() => {
    loadMembers();
  }, [loadMembers]);

  const inviteSelected = async () => {
    if (selectedUsers.length === 0) return;
    setInviting(true);
    setError(null);
    try {
      await channelsApi.inviteMembers(
        channel.uuid,
        selectedUsers.map((user) => user.uuid),
      );
      setSelectedUsers([]);
      await loadMembers();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to invite users");
    } finally {
      setInviting(false);
    }
  };

  const removeMember = async (userUuid: string) => {
    setError(null);
    try {
      await channelsApi.removeMember(channel.uuid, userUuid);
      await loadMembers();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to remove member");
    }
  };

  return (
    <div className="space-y-4">
      {loading ? (
        <p className="text-sm text-[hsl(var(--muted-foreground))]">Loading members...</p>
      ) : (
        <ul className="space-y-2">
          {members.map((member) => (
            <li
              key={member.user_uuid}
              className="flex items-center justify-between rounded border border-[hsl(var(--border))] px-3 py-2"
            >
              <div className="flex items-center gap-3 min-w-0">
                <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-[hsl(var(--primary))]/15 text-xs font-semibold">
                  {initials(member.display_name)}
                </span>
                <div className="min-w-0">
                  <p className="text-sm font-medium truncate">
                    {member.display_name}
                    {member.role === "owner" && (
                      <span className="ml-2 text-xs text-[hsl(var(--muted-foreground))]">Owner</span>
                    )}
                  </p>
                  <p className="text-xs text-[hsl(var(--muted-foreground))] truncate">{member.email}</p>
                </div>
              </div>
              {isOwner && member.user_uuid !== currentUserUuid && (
                <Button variant="outline" className="h-8 px-2 text-xs" onClick={() => removeMember(member.user_uuid)}>
                  Remove
                </Button>
              )}
            </li>
          ))}
        </ul>
      )}

      {isOwner && (
        <div className="space-y-2 border-t border-[hsl(var(--border))] pt-4">
          <p className="text-sm font-medium">Invite people</p>
          <UserSearchPicker selected={selectedUsers} onChange={setSelectedUsers} />
          <Button
            className="w-full"
            disabled={selectedUsers.length === 0 || inviting}
            onClick={inviteSelected}
          >
            {inviting ? "Inviting..." : "Invite selected"}
          </Button>
        </div>
      )}

      {error && <p className="text-sm text-[hsl(var(--destructive))]">{error}</p>}
    </div>
  );
}
