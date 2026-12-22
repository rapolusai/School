"use client";

import { ArrowRight, CircleAlert, Info, MessageCircle } from "lucide-react";
import Link from "next/link";
import { useAuth } from "@/lib/auth";
import { whatsAppApi, type WhatsAppSettings } from "@/lib/direct-pay-api";
import { formatPaise } from "@/lib/format";
import { useI18n } from "@/lib/i18n";
import { hasPermission, PERMISSIONS } from "@/lib/permissions";
import { useApiData } from "@/lib/use-api-data";

/** Below this many Rapolus WhatsApp messages the school is warned to buy a pack. */
export const LOW_CREDITS = 50;

export type CreditLevel = "ok" | "low" | "empty";

export function creditLevel(credits: number): CreditLevel {
  if (credits <= 0) return "empty";
  return credits < LOW_CREDITS ? "low" : "ok";
}

/** The school's WhatsApp settings, for staff who manage settings or read messages; null for everyone else. */
function useWhatsApp(): WhatsAppSettings | null {
  const { me } = useAuth();
  const allowed =
    Boolean(me?.tenant) &&
    (hasPermission(me, PERMISSIONS.settingsManage) || hasPermission(me, PERMISSIONS.messagesRead));
  const settings = useApiData(allowed ? "whatsapp:settings" : null, whatsAppApi.settings);
  return allowed ? (settings.data ?? null) : null;
}

/** Top bar: "WhatsApp 320 left" (Rapolus WhatsApp) or "WhatsApp: 2 to send" (own WhatsApp), linking to Messages. */
export function WhatsAppCreditsChip() {
  const { t } = useI18n();
  const data = useWhatsApp();
  if (!data || data.mode === "OFF") return null;
  if (data.mode === "OWN" && data.waitingInOutbox === 0) return null;
  const level = data.mode === "RAPOLUS" ? creditLevel(data.credits) : "ok";
  const tone = level === "empty" ? "pill-bad" : level === "low" ? "pill-warn" : "pill-good";
  const text =
    data.mode === "RAPOLUS"
      ? t("whatsapp.chip.left", { count: data.credits.toLocaleString("en-IN") })
      : t("whatsapp.chip.toSend", { count: data.waitingInOutbox });
  return (
    <Link
      href="/app/messages"
      className={`pill ${tone} hidden sm:inline-flex`}
      data-testid="whatsapp-chip"
      title={t("whatsapp.chip.title")}
    >
      <MessageCircle size={14} aria-hidden="true" />
      {text}
    </Link>
  );
}

/** On every page for the school's staff: Rapolus WhatsApp messages are running low or have run out. */
export function WhatsAppLowBanner({ pathname }: { pathname: string }) {
  const { t } = useI18n();
  const data = useWhatsApp();
  if (!data || data.mode !== "RAPOLUS" || pathname === "/app/messages") return null;
  const level = creditLevel(data.credits);
  if (level === "ok") return null;
  const vars = {
    count: data.credits.toLocaleString("en-IN"),
    pack: data.packMessages.toLocaleString("en-IN"),
    price: formatPaise(data.packPricePaise),
  };
  return (
    <div
      className={`alert ${level === "empty" ? "alert-bad" : "alert-warn"} no-print flex-wrap items-center`}
      role="status"
      data-testid="whatsapp-low"
    >
      <CircleAlert size={18} aria-hidden="true" className="flex-none" />
      <span className="min-w-0 flex-1">
        {t(level === "empty" ? "whatsapp.banner.empty" : "whatsapp.banner.low", vars)}
      </span>
      <Link href="/app/messages" className="link inline-flex items-center gap-1 whitespace-nowrap">
        {t("whatsapp.banner.link")}
        <ArrowRight size={16} aria-hidden="true" />
      </Link>
    </div>
  );
}

/** On Messages: says messages are only recorded, until Rapolus WhatsApp really reaches phones. */
export function SimulatedNote() {
  const { t } = useI18n();
  const data = useWhatsApp();
  if (data?.sendingLive) return null;
  return (
    <div className="alert alert-info" data-testid="simulated-note">
      <Info size={18} aria-hidden="true" className="mt-0.5 flex-none" />
      <span>{t("messages.simulatedNote")}</span>
    </div>
  );
}
