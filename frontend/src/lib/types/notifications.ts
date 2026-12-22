/** Types mirroring docs/api/phase-1-attendance.md (messages and alert settings). Keep in sync with the contract. */

import type { PlainDate } from "./school";

export const MESSAGE_CHANNELS = ["WHATSAPP", "SMS", "EMAIL"] as const;
export type MessageChannel = (typeof MESSAGE_CHANNELS)[number];

/** READY: waiting on the "Send from your phone" page (Own phone mode). */
export const MESSAGE_STATUSES = ["QUEUED", "READY", "SENT", "SIMULATED", "FAILED", "SKIPPED"] as const;
export type MessageStatus = (typeof MESSAGE_STATUSES)[number];

export type MessageRow = {
  id: string;
  /** ISO-8601 instant */
  createdAt: string;
  channel: MessageChannel;
  /** Always masked by the API, e.g. "98765•••01". */
  recipient: string;
  recipientName: string | null;
  templateKey: string;
  status: MessageStatus;
  attempts: number;
  sentAt: string | null;
  /** Only while QUEUED. */
  nextAttemptAt: string | null;
  lastError: string | null;
  relatedType: string | null;
  relatedId: string | null;
  relatedLabel: string | null;
  /** Who sent it from their own phone (Own phone mode). */
  sentByName?: string | null;
};

export type MessageDetail = MessageRow & {
  language: "en" | "hi" | "te";
  body: string;
  fallbackChannel: MessageChannel | null;
};

export type MessagePage = { items: MessageRow[]; page: number; size: number; total: number };

export type MessageQuery = {
  from?: PlainDate;
  to?: PlainDate;
  channel?: MessageChannel;
  status?: MessageStatus;
  q?: string;
  relatedId?: string;
  page?: number;
  size?: number;
};

export const ALERT_CHANNELS = ["WHATSAPP_SMS", "SMS"] as const;
export type AlertChannel = (typeof ALERT_CHANNELS)[number];

export type AlertLanguage = "en" | "hi" | "te";

/** A select's value as an alert language (English for anything unknown). */
export function alertLanguageOf(value: string): AlertLanguage {
  return value === "hi" || value === "te" ? value : "en";
}

export type NotificationSettings = {
  absenceAlertsEnabled: boolean;
  absenceAlertChannel: AlertChannel;
  alertLanguage: AlertLanguage;
  quietHoursEnabled: boolean;
  /** "HH:mm", India time */
  quietHoursStart: string;
  quietHoursEnd: string;
  /** How WhatsApp messages go out. Left out on save, it stays as it is. */
  whatsAppMode?: WhatsAppMode;
  /** False while the platform default applies (read only). */
  whatsAppModeChosen?: boolean;
};

/** Off, Own phone (staff send each message from their WhatsApp) or Automatic (WhatsApp Business API). */
export const WHATSAPP_MODES = ["OFF", "OWN_PHONE", "AUTOMATIC"] as const;
export type WhatsAppMode = (typeof WHATSAPP_MODES)[number];

/** A message waiting on the "Send from your phone" page: full number and text, and its wa.me link. */
export type OutboxRow = {
  id: string;
  createdAt: string;
  channel: MessageChannel;
  phone: string;
  /** https://wa.me/<number>?text=<message> */
  waLink: string;
  recipientName: string | null;
  templateKey: string;
  language: "en" | "hi" | "te";
  body: string;
  relatedType: string | null;
  relatedId: string | null;
  relatedLabel: string | null;
};

export type OutboxPage = {
  items: OutboxRow[];
  page: number;
  size: number;
  total: number;
  /** How many wait per template, for the filter chips. */
  byTemplate: Record<string, number>;
  mode: WhatsAppMode;
};

export type OutboxSummary = { mode: WhatsAppMode; waiting: number };

export type OutboxResult = { id: string; status: MessageStatus; sentAt: string | null; sentByName: string | null };
