import { apiFetch } from "@/lib/api";

/** One sign-in of the shared demo school: the role's mailbox key and its email. */
export type DemoLogin = { role: string; email: string };

/** The shared demo school's sign-in details (fake data only); enabled is false when the demo is off. */
export type DemoInfo = { enabled: boolean; schoolCode: string | null; password: string | null; logins: DemoLogin[] };

export const demoApi = {
  info: () => apiFetch<DemoInfo>("/api/public/demo", { auth: false }),
};
