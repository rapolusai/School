"use client";

import { usePathname } from "next/navigation";
import { useEffect } from "react";
import { useI18n } from "@/lib/i18n";
import { notificationsApi } from "@/lib/notifications-api";
import { useApiData } from "@/lib/use-api-data";

/** Fired by the "Send from your phone" page when it sends or skips messages, so the menu count follows. */
export const PHONE_OUTBOX_CHANGED = "akshara:phone-outbox-changed";

export function notifyPhoneOutboxChanged() {
  if (typeof window !== "undefined") window.dispatchEvent(new Event(PHONE_OUTBOX_CHANGED));
}

/** How many WhatsApp messages wait on "Send from your phone"; nothing when none wait. Refreshed on navigation. */
export function PhoneOutboxBadge() {
  const { t } = useI18n();
  const pathname = usePathname();
  const summary = useApiData(`phone-outbox:summary:${pathname}`, notificationsApi.outboxSummary);
  const { reload } = summary;
  useEffect(() => {
    window.addEventListener(PHONE_OUTBOX_CHANGED, reload);
    return () => window.removeEventListener(PHONE_OUTBOX_CHANGED, reload);
  }, [reload]);
  const waiting = summary.data?.waiting ?? 0;
  if (waiting <= 0) return null;
  return (
    <span className="nav-badge num" data-testid="phone-outbox-badge" title={t("outbox.badge", { count: waiting })}>
      {waiting > 99 ? "99+" : waiting}
      <span className="sr-only"> {t("outbox.badge", { count: waiting })}</span>
    </span>
  );
}
