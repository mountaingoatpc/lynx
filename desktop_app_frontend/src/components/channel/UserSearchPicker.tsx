import { useEffect, useState } from "react";
import { usersApi, type User } from "@/api/users";
import { Input } from "@/components/ui/input";
import { X } from "lucide-react";

function initials(name: string): string {
  const parts = name.trim().split(/\s+/);
  if (parts.length >= 2) {
    return `${parts[0][0]}${parts[1][0]}`.toUpperCase();
  }
  return (name[0] ?? "?").toUpperCase();
}

interface UserSearchPickerProps {
  selected: User[];
  onChange: (users: User[]) => void;
  placeholder?: string;
}

export function UserSearchPicker({ selected, onChange, placeholder = "Search people..." }: UserSearchPickerProps) {
  const [query, setQuery] = useState("");
  const [results, setResults] = useState<User[]>([]);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (query.trim().length < 2) {
      setResults([]);
      return;
    }

    const timer = window.setTimeout(async () => {
      setLoading(true);
      try {
        const users = await usersApi.search(query.trim());
        const selectedIds = new Set(selected.map((user) => user.uuid));
        setResults(users.filter((user) => !selectedIds.has(user.uuid)));
      } catch {
        setResults([]);
      } finally {
        setLoading(false);
      }
    }, 250);

    return () => window.clearTimeout(timer);
  }, [query, selected]);

  const addUser = (user: User) => {
    onChange([...selected, user]);
    setQuery("");
    setResults([]);
  };

  const removeUser = (userUuid: string) => {
    onChange(selected.filter((user) => user.uuid !== userUuid));
  };

  return (
    <div className="space-y-2">
      {selected.length > 0 && (
        <div className="flex flex-wrap gap-2">
          {selected.map((user) => (
            <span
              key={user.uuid}
              className="inline-flex items-center gap-1 rounded-full bg-[hsl(var(--muted))] px-2 py-1 text-xs"
            >
              {user.display_name}
              <button
                type="button"
                onClick={() => removeUser(user.uuid)}
                className="cursor-pointer text-[hsl(var(--muted-foreground))] hover:text-[hsl(var(--foreground))]"
              >
                <X className="w-3 h-3" />
              </button>
            </span>
          ))}
        </div>
      )}

      <Input
        value={query}
        onChange={(e) => setQuery(e.target.value)}
        placeholder={placeholder}
        className="h-9 text-sm"
      />

      {loading && <p className="text-xs text-[hsl(var(--muted-foreground))]">Searching...</p>}

      {results.length > 0 && (
        <div className="max-h-40 overflow-y-auto rounded border border-[hsl(var(--border))] bg-[hsl(var(--background))]">
          {results.map((user) => (
            <button
              key={user.uuid}
              type="button"
              onClick={() => addUser(user)}
              className="flex w-full items-center gap-2 px-3 py-2 text-left text-sm hover:bg-[hsl(var(--muted))] cursor-pointer"
            >
              <span className="flex h-7 w-7 items-center justify-center rounded-full bg-[hsl(var(--primary))]/15 text-xs font-semibold">
                {initials(user.display_name)}
              </span>
              <span>
                <span className="block font-medium">{user.display_name}</span>
                <span className="block text-xs text-[hsl(var(--muted-foreground))]">{user.email}</span>
              </span>
            </button>
          ))}
        </div>
      )}
    </div>
  );
}
