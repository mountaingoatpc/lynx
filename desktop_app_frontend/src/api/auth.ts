import { fetchApi, removeAuthToken, setAuthToken } from "./client";

export interface User {
  uuid: string;
  email: string;
  first_name: string;
  last_name: string;
  username: string;
  display_name: string;
}

export interface AuthResponse {
  token: string;
  user: User;
}

export interface RegisterPayload {
  email: string;
  first_name: string;
  last_name: string;
  username: string;
  password: string;
  password_confirm: string;
}

export const authApi = {
  async register(payload: RegisterPayload): Promise<AuthResponse> {
    const res = await fetchApi<AuthResponse>("/auth/register", {
      method: "POST",
      body: JSON.stringify(payload),
    });
    setAuthToken(res.token);
    return res;
  },

  async login(email: string, password: string): Promise<AuthResponse> {
    const res = await fetchApi<AuthResponse>("/auth/login", {
      method: "POST",
      body: JSON.stringify({ email, password }),
    });
    setAuthToken(res.token);
    return res;
  },

  async getMe(): Promise<User> {
    return fetchApi<User>("/auth/me");
  },

  logout(): void {
    removeAuthToken();
  },
};
