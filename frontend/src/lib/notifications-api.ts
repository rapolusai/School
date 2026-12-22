import { apiFetch, pathSegment } from "./api";
import type {
  MessageDetail,
  MessagePage,
  MessageQuery,
  NotificationSettings,
  OutboxPage,
  OutboxResult,
  OutboxSummary,
} from "./types";

/* Endpoint helpers for docs/api/phase-1-attendance.md (message log and alert settings). */

/** "?from=…&status=…" from the set filters only. Exported for tests. */
export function messageQueryString(query: MessageQuery): string {
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(query)) {
    if (value === undefined || value === null || value === "") continue;
    params.set(key, String(value));
  }
  const text = params.toString();
  return text ? `?${text}` : "";
}

export const notificationsApi = {
  listMessages: (query: MessageQuery = {}) => apiFetch<MessagePage>(`/api/messages${messageQueryString(query)}`),
  getMessage: (messageId: string) => apiFetch<MessageDetail>(`/api/messages/${pathSegment(messageId)}`),
  getSettings: () => apiFetch<NotificationSettings>("/api/notifications/settings"),
  updateSettings: (body: NotificationSettings) =>
    apiFetch<NotificationSettings>("/api/notifications/settings", { method: "PUT", body }),
  /* "Send from your phone" (messages.send): WhatsApp messages waiting for a member of staff to send. */
  listOutbox: (templateKey?: string, page = 0, size = 25) =>
    apiFetch<OutboxPage>(
      `/api/messages/phone-outbox${messageQueryString({ templateKey: templateKey || undefined, page, size } as MessageQuery)}`,
    ),
  outboxSummary: () => apiFetch<OutboxSummary>("/api/messages/phone-outbox/summary"),
  markOutboxSent: (id: string) =>
    apiFetch<OutboxResult>(`/api/messages/phone-outbox/${pathSegment(id)}/sent`, { method: "POST", body: {} }),
  skipOutbox: (id: string) =>
    apiFetch<OutboxResult>(`/api/messages/phone-outbox/${pathSegment(id)}/skip`, { method: "POST", body: {} }),
  skipAllOutbox: (templateKey?: string) =>
    apiFetch<{ skipped: number }>("/api/messages/phone-outbox/skip-all", {
      method: "POST",
      body: templateKey ? { templateKey } : {},
    }),
};
