export interface AppConfig {
  apiBaseUrl: string;
  livekitUrl: string;
}

export function getConfig(): AppConfig {
  return {
    apiBaseUrl: import.meta.env.VITE_API_URL || "/api",
    livekitUrl: import.meta.env.VITE_LIVEKIT_URL || "ws://localhost:7880",
  };
}

const SERVER_URL_KEY = "lynx_server_url";

export function getServerUrl(): string {
  return localStorage.getItem(SERVER_URL_KEY) || getConfig().apiBaseUrl.replace(/\/api$/, "");
}

export function setServerUrl(url: string): void {
  localStorage.setItem(SERVER_URL_KEY, url.replace(/\/$/, ""));
}

export function getEffectiveApiUrl(): string {
  const server = getServerUrl();
  return `${server}/api`;
}

export function getEffectiveLivekitUrl(): string {
  const server = getServerUrl();
  if (server.startsWith("https://")) {
    return server.replace("https://", "wss://") + "/livekit";
  }
  if (server.startsWith("http://")) {
    return server.replace("http://", "ws://") + "/livekit";
  }
  return getConfig().livekitUrl;
}
