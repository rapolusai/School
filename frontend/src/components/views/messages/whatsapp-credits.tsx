"use client";

import { MessageCircle, TriangleAlert } from "lucide-react";
import Link from "next/link";
import { useEffect, useSyncExternalStore } from "react";
import { useAuth } from "@/lib/auth";
import { whatsAppApi, type WhatsAppSettings } from "@/lib/direct-pay-api";
import { useI18n } from "@/lib/i18n";
import { hasPermission, PERMISSIONS } from "@/lib/permissions";

/*
 * The school's Rapolus WhatsApp balance for its admins (settings.manage), shared by the top-bar chip, the low-balance
 * banner and the Messages page: loaded once per school and reloaded whenever the Messages page changes it.
 */
type State = { tenantId: string | null; data: WhatsAppSettings | null };

let state: State = { tenantId: null, data: null };
let loading: string | null = null;
const listeners = new Set<() => void>();

function publish(next: State) {
  state = next;
  listeners.forEach((listener) => listener());
}

async function load(tenantId: string) {
  loading = tenantId;
  try {
    publish({ tenantId, data: await whatsAppApi.settings() });
  } catch {
    publish({ tenantId, data: null });
  } finally {
    loading = null;
  }
}

function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

/** Call after the balance or the WhatsApp choice changed, so the chip and banner follow. */
export function setWhatsAppBalance(tenantId: string, data: WhatsAppSettings) {
  publish({ tenantId, data });
}

/** The school's WhatsApp settings for an admin, or null (not an admin, the Super Admin, or still loading). */
export function useWhatsAppBalance(): WhatsAppSettings | null {
  const { me } = useAuth();
  const tenantId = me?.tenant && hasPermission(me, PERMISSIONS.settingsManage) ? me.tenant.id : null;
  const snapshot = useSyncExternalStore(
    subscribe,
    () => state,
    () => state,
  );
  useEffect(() => {
    if (tenantId && state.tenantId !== tenantId && loading !== tenantId) void load(tenantId);
  }, [tenantId]);
  return tenantId && snapshot.tenantId === tenantId ? snapshot.data : null;
}

/** Top bar, for admins on Rapolus WhatsApp: messages left, red when low. Opens the Messages page. */
export function WhatsAppChip() {
  const { t } = useI18n();
  const data = useWhatsAppBalance();
  if (!data || data.mode !== "RAPOLUS") return null;
  const low = data.credits < data.lowBalance;
  return (
    <Link
      href="/app/messages"
      className={`pill ${low ? "pill-bad" : "pill-neutral"} hidden items-center gap-1 whitespace-nowrap md:inline-flex`}
      data-testid="whatsapp-chip"
    >
      <MessageCircle size={14} aria-hidden="true" />
      {t("whatsapp.chip", { count: data.credits.toLocaleString("en-IN") })}
    </Link>
  );
}

/** Every page but Messages, for admins on Rapolus WhatsApp with few or no messages left. */
export function WhatsAppLowBanner({ pathname }: { pathname: string }) {
  const { t } = useI18n();
  const data = useWhatsAppBalance();
  if (!data || data.mode !== "RAPOLUS" || data.credits >= data.lowBalance) return null;
  if (pathname === "/app/messages" || pathname.startsWith("/app/messages/")) return null;
  const empty = data.credits === 0;
  return (
    <div
      className={`alert ${empty ? "alert-bad" : "alert-warn"} no-print flex-wrap items-center`}
      role="status"
      data-testid="whatsapp-low-banner"
    >
      <TriangleAlert size={18} aria-hidden="true" className="flex-none" />
      <span className="min-w-0 flex-1">
        {t(empty ? "whatsapp.empty" : "whatsapp.low", { count: data.credits.toLocaleString("en-IN") })}
      </span>
      <Link href="/app/messages" className="link whitespace-nowrap">
        {t("whatsapp.title")}
      </Link>
    </div>
  );
}
