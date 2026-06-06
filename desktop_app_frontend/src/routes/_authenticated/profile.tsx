import { createFileRoute, useNavigate } from "@tanstack/react-router";
import { Button } from "@/components/ui/button";
import { useAuth } from "@/hooks/use-auth";
import { ArrowLeft, LogOut } from "lucide-react";

export const Route = createFileRoute("/_authenticated/profile")({
  component: ProfilePage,
});

function ProfilePage() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  const handleLogout = () => {
    logout();
    navigate({ to: "/login", search: {} });
  };

  if (!user) return null;

  const initials = `${user.first_name[0] ?? ""}${user.last_name[0] ?? ""}`.toUpperCase() || "?";

  return (
    <div className="h-full flex flex-col">
      <header className="border-b border-[hsl(var(--border))] p-4 flex items-center gap-3">
        <button
          type="button"
          onClick={() => navigate({ to: "/channels", search: {} })}
          className="cursor-pointer text-[hsl(var(--muted-foreground))] hover:text-[hsl(var(--foreground))]"
        >
          <ArrowLeft className="w-5 h-5" />
        </button>
        <h1 className="text-lg font-semibold">Profile</h1>
      </header>

      <main className="flex-1 p-6 max-w-lg">
        <div className="flex items-center gap-4 mb-8">
          <span className="flex h-16 w-16 items-center justify-center rounded-full bg-[hsl(var(--primary))]/15 text-xl font-bold">
            {initials}
          </span>
          <div>
            <h2 className="text-xl font-semibold">{user.display_name}</h2>
            <p className="text-sm text-[hsl(var(--muted-foreground))]">@{user.username}</p>
          </div>
        </div>

        <dl className="space-y-4 rounded-lg border border-[hsl(var(--border))] p-4">
          <div>
            <dt className="text-xs font-medium text-[hsl(var(--muted-foreground))] uppercase">First name</dt>
            <dd className="text-sm mt-1">{user.first_name}</dd>
          </div>
          <div>
            <dt className="text-xs font-medium text-[hsl(var(--muted-foreground))] uppercase">Last name</dt>
            <dd className="text-sm mt-1">{user.last_name}</dd>
          </div>
          <div>
            <dt className="text-xs font-medium text-[hsl(var(--muted-foreground))] uppercase">Username</dt>
            <dd className="text-sm mt-1">@{user.username}</dd>
          </div>
          <div>
            <dt className="text-xs font-medium text-[hsl(var(--muted-foreground))] uppercase">Email</dt>
            <dd className="text-sm mt-1">{user.email}</dd>
          </div>
        </dl>

        <Button variant="destructive" className="w-full mt-8 gap-2" onClick={handleLogout}>
          <LogOut className="w-4 h-4" />
          Log out
        </Button>
      </main>
    </div>
  );
}
