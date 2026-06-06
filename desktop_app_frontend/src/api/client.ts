import { getEffectiveApiUrl } from "@/config";

const AUTH_TOKEN_KEY = "lynx_token";

export class ApiError extends Error {
  constructor(
    public status: number,
    public statusText: string,
    message?: string,
  ) {
    super(message || `API Error: ${status} ${statusText}`);
  }
}

export function getAuthToken(): string | null {
  return localStorage.getItem(AUTH_TOKEN_KEY);
}

export function setAuthToken(token: string): void {
  localStorage.setItem(AUTH_TOKEN_KEY, token);
}

export function removeAuthToken(): void {
  localStorage.removeItem(AUTH_TOKEN_KEY);
}

export async function fetchApi<T>(endpoint: string, options: RequestInit = {}): Promise<T> {
  const token = getAuthToken();
  const headers: Record<string, string> = {
    "Content-Type": "application/json",
    ...(options.headers as Record<string, string>),
  };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  const response = await fetch(`${getEffectiveApiUrl()}${endpoint}`, { ...options, headers });

  if (response.status === 401) {
    removeAuthToken();
    window.location.href = "/login";
    throw new ApiError(response.status, response.statusText, "Unauthorized");
  }

  if (!response.ok) {
    let message: string | undefined;
    try {
      const err = await response.json();
      message = err.detail ?? err.error;
    } catch {
      /* ignore */
    }
    throw new ApiError(response.status, response.statusText, message);
  }

  const text = await response.text();
  return text ? (JSON.parse(text) as T) : ({} as T);
}
