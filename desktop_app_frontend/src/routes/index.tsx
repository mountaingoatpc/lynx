import { createFileRoute, redirect } from "@tanstack/react-router";
import { getAuthToken } from "@/api/client";

export const Route = createFileRoute("/")({
  beforeLoad: () => {
    if (getAuthToken()) {
      throw redirect({ to: "/channels", search: {} });
    }
    throw redirect({ to: "/login", search: {} });
  },
});
