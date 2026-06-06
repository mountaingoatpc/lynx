import { useState } from "react";
import { type User } from "@/api/users";
import { UserSearchPicker } from "@/components/channel/UserSearchPicker";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";

interface CreateChannelDialogProps {
  open: boolean;
  onClose: () => void;
  onCreate: (name: string, memberUuids: string[]) => Promise<void>;
}

export function CreateChannelDialog({ open, onClose, onCreate }: CreateChannelDialogProps) {
  const [name, setName] = useState("");
  const [selectedUsers, setSelectedUsers] = useState<User[]>([]);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (!open) return null;

  const reset = () => {
    setName("");
    setSelectedUsers([]);
    setError(null);
  };

  const handleClose = () => {
    reset();
    onClose();
  };

  const handleCreate = async () => {
    const trimmed = name.trim();
    if (!trimmed) return;
    setSubmitting(true);
    setError(null);
    try {
      await onCreate(
        trimmed,
        selectedUsers.map((user) => user.uuid),
      );
      reset();
      onClose();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to create channel");
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 p-4">
      <div className="w-full max-w-md rounded-lg border border-[hsl(var(--border))] bg-[hsl(var(--card))] p-5 shadow-lg">
        <h2 className="text-lg font-semibold mb-4">Create channel</h2>

        <div className="space-y-4">
          <div>
            <label className="text-sm font-medium mb-1 block">Channel name</label>
            <Input
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="general"
              className="h-9"
              autoFocus
            />
          </div>

          <div>
            <label className="text-sm font-medium mb-1 block">Invite people (optional)</label>
            <UserSearchPicker selected={selectedUsers} onChange={setSelectedUsers} />
          </div>

          {error && <p className="text-sm text-[hsl(var(--destructive))]">{error}</p>}

          <div className="flex justify-end gap-2">
            <Button variant="outline" onClick={handleClose} disabled={submitting}>
              Cancel
            </Button>
            <Button onClick={handleCreate} disabled={!name.trim() || submitting}>
              {submitting ? "Creating..." : "Create"}
            </Button>
          </div>
        </div>
      </div>
    </div>
  );
}
