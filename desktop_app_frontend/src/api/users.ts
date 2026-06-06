import { fetchApi } from "./client";

export interface User {
  uuid: string;
  email: string;
  first_name: string;
  last_name: string;
  username: string;
  display_name: string;
}

export const usersApi = {
  async list(): Promise<User[]> {
    return fetchApi<User[]>("/users");
  },

  async search(query: string, limit = 10): Promise<User[]> {
    const params = new URLSearchParams({ q: query, limit: String(limit) });
    return fetchApi<User[]>(`/users/search?${params.toString()}`);
  },

  async openDirect(userUuid: string) {
    return fetchApi<import("./channels").Channel>("/channels/direct", {
      method: "POST",
      body: JSON.stringify({ user_uuid: userUuid }),
    });
  },
};
