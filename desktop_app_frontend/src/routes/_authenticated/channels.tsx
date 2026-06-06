import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { useCallback, useEffect, useState } from "react";
import { channelsApi, type Channel } from "@/api/channels";
import { ChannelView } from "@/components/ChannelView";
import { CreateChannelDialog } from "@/components/channel/CreateChannelDialog";
import { Button } from "@/components/ui/button";
import { useAuth } from "@/hooks/use-auth";
import { Plus, Hash } from "lucide-react";

export const Route = createFileRoute("/_authenticated/channels")({
  component: ChannelsPage,
});

function ChannelsPage() {
  const { user } = useAuth();
  const [channels, setChannels] = useState<Channel[]>([]);
  const [selected, setSelected] = useState<Channel | null>(null);
  const [showCreate, setShowCreate] = useState(false);

  const loadChannels = useCallback(async () => {
    const data = await channelsApi.list();
    setChannels(data);
    if (data.length > 0 && !selected) {
      setSelected(data[0]);
    }
  }, [selected]);

  useEffect(() => {
    loadChannels();
  }, [loadChannels]);

  const createChannel = async (name: string, memberUuids: string[]) => {
    const channel = await channelsApi.create(name, { memberUuids });
    await loadChannels();
    setSelected(channel);
  };

  return (
    <div className="h-full flex">
      <aside className="w-64 border-r border-[hsl(var(--border))] flex flex-col bg-[hsl(var(--card))]">
        <div className="p-4 border-b border-[hsl(var(--border))]">
          <h1 className="font-bold text-lg">Lynx</h1>
          <Link
            to="/profile"
            className="block text-xs text-[hsl(var(--muted-foreground))] truncate hover:text-[hsl(var(--primary))] cursor-pointer mt-1"
          >
            {user?.display_name}
          </Link>
        </div>

        <div className="p-2 flex-1 overflow-y-auto">
          <div className="flex items-center justify-between px-2 py-1 mb-2">
            <span className="text-xs font-semibold text-[hsl(var(--muted-foreground))] uppercase">Channels</span>
            <button type="button" onClick={() => setShowCreate(true)} className="cursor-pointer">
              <Plus className="w-4 h-4" />
            </button>
          </div>

          {channels.map((ch) => (
            <button
              key={ch.uuid}
              type="button"
              onClick={() => setSelected(ch)}
              className={`w-full flex items-center gap-2 px-2 py-2 rounded text-sm cursor-pointer ${
                selected?.uuid === ch.uuid
                  ? "bg-[hsl(var(--primary))]/10 text-[hsl(var(--primary))]"
                  : "hover:bg-[hsl(var(--muted))]"
              }`}
            >
              <Hash className="w-4 h-4" />
              {ch.name}
            </button>
          ))}
        </div>
      </aside>

      <main className="flex-1 flex flex-col min-w-0">
        {selected && user ? (
          <ChannelView channel={selected} currentUserUuid={user.uuid} />
        ) : (
          <div className="flex-1 flex items-center justify-center text-[hsl(var(--muted-foreground))]">
            Select or create a channel
          </div>
        )}
      </main>

      <CreateChannelDialog
        open={showCreate}
        onClose={() => setShowCreate(false)}
        onCreate={createChannel}
      />
    </div>
  );
}
