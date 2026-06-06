import { createFileRoute, useNavigate } from "@tanstack/react-router";
import { useState } from "react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { useAuth } from "@/hooks/use-auth";
import { getServerUrl, setServerUrl } from "@/config";

export const Route = createFileRoute("/login")({
  component: LoginPage,
});

function LoginPage() {
  const { login, register } = useAuth();
  const navigate = useNavigate();
  const [isRegister, setIsRegister] = useState(false);
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [passwordConfirm, setPasswordConfirm] = useState("");
  const [firstName, setFirstName] = useState("");
  const [lastName, setLastName] = useState("");
  const [username, setUsername] = useState("");
  const [serverUrl, setServerUrlState] = useState(getServerUrl());
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setLoading(true);
    setServerUrl(serverUrl);

    if (isRegister && password !== passwordConfirm) {
      setError("Passwords do not match");
      setLoading(false);
      return;
    }

    const result = isRegister
      ? await register({
          email,
          first_name: firstName.trim(),
          last_name: lastName.trim(),
          username: username.trim().toLowerCase(),
          password,
          password_confirm: passwordConfirm,
        })
      : await login(email, password);

    setLoading(false);
    if (result.error) {
      setError(result.error);
      return;
    }
    navigate({ to: "/channels", search: {} });
  };

  return (
    <div className="min-h-full flex items-center justify-center p-4 bg-[#F5F2EB]">
      <form
        onSubmit={handleSubmit}
        className="w-full max-w-md space-y-4 rounded-[var(--radius)] border border-[hsl(var(--border))] bg-[hsl(var(--card))] p-8 shadow-sm text-[#1A1D21]"
      >
        <img
          src="/lynx-logo.png"
          alt="Lynx — Secure voice. Tactical connection."
          className="w-full max-h-48 object-contain mx-auto"
        />

        <div>
          <label className="text-sm font-semibold text-[#1A1D21]">Server URL</label>
          <Input
            className="text-[#1A1D21]"
            value={serverUrl}
            onChange={(e) => setServerUrlState(e.target.value)}
            placeholder="http://localhost or https://lynx.internal.company"
          />
        </div>

        {isRegister && (
          <>
            <div className="grid grid-cols-2 gap-3">
              <div>
                <label className="text-sm font-semibold text-[#1A1D21]">First name</label>
                <Input className="text-[#1A1D21]" value={firstName} onChange={(e) => setFirstName(e.target.value)} required />
              </div>
              <div>
                <label className="text-sm font-semibold text-[#1A1D21]">Last name</label>
                <Input className="text-[#1A1D21]" value={lastName} onChange={(e) => setLastName(e.target.value)} required />
              </div>
            </div>
            <div>
              <label className="text-sm font-semibold text-[#1A1D21]">Username</label>
              <Input
                className="text-[#1A1D21]"
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                placeholder="jane_doe"
                required
                minLength={3}
                maxLength={30}
              />
            </div>
          </>
        )}

        <div>
          <label className="text-sm font-semibold text-[#1A1D21]">Email</label>
          <Input className="text-[#1A1D21]" type="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
        </div>

        <div>
          <label className="text-sm font-semibold text-[#1A1D21]">Password</label>
          <Input
            className="text-[#1A1D21]"
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
            minLength={8}
          />
        </div>

        {isRegister && (
          <div>
            <label className="text-sm font-semibold text-[#1A1D21]">Confirm password</label>
            <Input
              className="text-[#1A1D21]"
              type="password"
              value={passwordConfirm}
              onChange={(e) => setPasswordConfirm(e.target.value)}
              required
              minLength={8}
            />
          </div>
        )}

        {error && <p className="text-sm text-[hsl(var(--destructive))]">{error}</p>}

        <Button type="submit" className="w-full" disabled={loading}>
          {loading ? "..." : isRegister ? "Register" : "Login"}
        </Button>

        <button
          type="button"
          className="w-full text-sm font-semibold text-[#1264A3] cursor-pointer"
          onClick={() => {
            setIsRegister(!isRegister);
            setError(null);
          }}
        >
          {isRegister ? "Already have an account? Login" : "Need an account? Register"}
        </button>
      </form>
    </div>
  );
}
