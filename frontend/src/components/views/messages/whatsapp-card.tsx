"use client";

import { Check, MessageCircle, PenLine, Send, ShoppingCart, SkipForward, Square, X } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { TextField } from "@/components/ui/field";
import { ErrorState, FormAlert, LoadingRows } from "@/components/ui/states";
import { useToast } from "@/components/ui/toast";
import { toApiError } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { waLink, whatsAppApi, type WhatsAppMode } from "@/lib/direct-pay-api";
import { errorMessage } from "@/lib/error-message";
import { formatDateTime, formatPaise } from "@/lib/format";
import { localeFor, useI18n } from "@/lib/i18n";
import { hasPermission, PERMISSIONS } from "@/lib/permissions";
import { useApiData } from "@/lib/use-api-data";

const MODES: WhatsAppMode[] = ["OFF", "OWN", "RAPOLUS"];

/** Messages page: how the school's WhatsApp messages go, its Rapolus balance and its own-WhatsApp outbox. */
export function WhatsAppCard() {
  const { t, lang } = useI18n();
  const locale = localeFor(lang);
  const { me } = useAuth();
  const { toast } = useToast();
  const canManage = hasPermission(me, PERMISSIONS.settingsManage);
  const settings = useApiData("whatsapp:settings", whatsAppApi.settings);
  const mode = settings.data?.mode;
  const outbox = useApiData(mode === "OWN" || (settings.data?.waitingInOutbox ?? 0) > 0 ? "whatsapp:outbox" : null,
    whatsAppApi.outbox);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState<string | null>(null);
  // "Send one by one": the outbox ids still to go in this run, and how many were sent or skipped.
  const [run, setRun] = useState<{ queue: string[]; done: number; total: number } | null>(null);
  const items = outbox.data ?? [];
  const current = run ? (items.find((item) => item.id === run.queue[0]) ?? null) : null;
  const openInWhatsApp = (itemId: string | undefined) => {
    const item = items.find((i) => i.id === itemId);
    // Opened from the tap itself, so the browser lets the new tab (or the WhatsApp app on a phone) open.
    if (item) window.open(waLink(item.phone, item.text), "_blank", "noopener,noreferrer");
  };
  const startRun = () => {
    if (items.length === 0) return;
    setRun({ queue: items.map((i) => i.id), done: 0, total: items.length });
    openInWhatsApp(items[0].id);
  };
  const advance = async (sent: boolean) => {
    if (!run) return;
    const [head, ...rest] = run.queue;
    if (sent && head) {
      setBusy(head);
      setError(null);
      try {
        await whatsAppApi.sent(head);
      } catch (caught) {
        setError(errorMessage(toApiError(caught), t));
        setBusy(null);
        return;
      }
      setBusy(null);
    }
    setRun({ queue: rest, done: run.done + 1, total: run.total });
    if (rest.length > 0) openInWhatsApp(rest[0]);
    else {
      toast(t("whatsapp.allDone"));
      setRun(null);
    }
    outbox.reload();
    settings.reload();
  };

  const change = async (next: WhatsAppMode) => {
    if (next === mode) return;
    setBusy("mode");
    setError(null);
    try {
      await whatsAppApi.change(next);
      toast(t("whatsapp.saved"));
      settings.reload();
    } catch (caught) {
      setError(errorMessage(toApiError(caught), t));
    } finally {
      setBusy(null);
    }
  };
  const buy = async () => {
    setBusy("pack");
    setError(null);
    try {
      await whatsAppApi.requestPack();
      toast(t("whatsapp.pack.requested"));
      settings.reload();
    } catch (caught) {
      setError(errorMessage(toApiError(caught), t));
    } finally {
      setBusy(null);
    }
  };
  const cancelPack = async (packId: string) => {
    setBusy("pack");
    setError(null);
    try {
      await whatsAppApi.cancelPack(packId);
      settings.reload();
    } catch (caught) {
      setError(errorMessage(toApiError(caught), t));
    } finally {
      setBusy(null);
    }
  };
  const markSent = async (messageId: string) => {
    setBusy(messageId);
    setError(null);
    try {
      await whatsAppApi.sent(messageId);
      outbox.reload();
      settings.reload();
    } catch (caught) {
      setError(errorMessage(toApiError(caught), t));
    } finally {
      setBusy(null);
    }
  };

  return (
    <section className="card flex flex-col gap-3" aria-labelledby="whatsapp-title" data-testid="whatsapp-card">
      <div className="card-head mb-0">
        <div>
          <h2 id="whatsapp-title" className="flex items-center gap-2">
            <MessageCircle size={18} aria-hidden="true" />
            {t("whatsapp.title")}
          </h2>
          <p className="mt-1 text-sm text-ink-2">{t("whatsapp.sub")}</p>
        </div>
        {canManage ? (
          <Link href="/app/messages/wording" className="btn btn-sm" data-testid="wording-link">
            <PenLine size={15} aria-hidden="true" />
            {t("wording.link")}
          </Link>
        ) : null}
      </div>
      <FormAlert message={error} />
      {settings.error && !settings.data ? (
        <ErrorState error={settings.error} onRetry={settings.reload} />
      ) : !settings.data ? (
        <LoadingRows rows={3} />
      ) : (
        <>
          <fieldset className="m-0 grid gap-2 border-0 p-0 md:grid-cols-3" disabled={!canManage || busy === "mode"}>
            <legend className="sr-only">{t("whatsapp.title")}</legend>
            {MODES.map((m) => (
              <label
                key={m}
                className={`cursor-pointer rounded-xl border p-3 ${m === mode ? "border-brand bg-brand/5" : "border-line"}`}
              >
                <span className="flex items-center gap-2 font-semibold">
                  <input type="radio" name="whatsapp-mode" value={m} checked={m === mode} onChange={() => change(m)} />
                  {t(`whatsapp.mode.${m}`)}
                </span>
                <span className="mt-1 block text-[12.5px] text-ink-2">
                  {t(`whatsapp.mode.${m}.hint`, {
                    pack: settings.data!.packMessages.toLocaleString("en-IN"),
                    price: formatPaise(settings.data!.packPricePaise),
                  })}
                </span>
              </label>
            ))}
          </fieldset>
          {mode === "RAPOLUS" ? (
            <p className={`text-sm ${settings.data.credits === 0 ? "text-bad" : ""}`} data-testid="whatsapp-credits">
              {t(settings.data.credits === 0 ? "whatsapp.noCredits" : "whatsapp.credits", {
                count: settings.data.credits.toLocaleString("en-IN"),
                pack: settings.data.packMessages.toLocaleString("en-IN"),
                price: formatPaise(settings.data.packPricePaise),
              })}
            </p>
          ) : null}
          {mode === "RAPOLUS" && canManage ? (
            settings.data.openPack ? (
              <div className="alert alert-info flex-wrap items-center" data-testid="whatsapp-pack-open">
                <span className="min-w-0 flex-1 text-sm">
                  {t("whatsapp.pack.waiting", {
                    pack: settings.data.openPack.messages.toLocaleString("en-IN"),
                    price: formatPaise(settings.data.openPack.pricePaise),
                    date: formatDateTime(settings.data.openPack.requestedAt, locale),
                    name: settings.data.openPack.requestedBy,
                  })}
                </span>
                <button
                  type="button"
                  className="btn btn-sm"
                  disabled={busy === "pack"}
                  onClick={() => cancelPack(settings.data!.openPack!.id)}
                >
                  <X size={15} aria-hidden="true" />
                  {t("whatsapp.pack.cancel")}
                </button>
              </div>
            ) : (
              <div>
                <button
                  type="button"
                  className="btn btn-primary btn-sm"
                  disabled={busy === "pack"}
                  onClick={buy}
                  data-testid="whatsapp-buy"
                >
                  <ShoppingCart size={15} aria-hidden="true" />
                  {t("whatsapp.pack.buy", {
                    pack: settings.data.packMessages.toLocaleString("en-IN"),
                    price: formatPaise(settings.data.packPricePaise),
                  })}
                </button>
                <p className="mt-1 text-[12.5px] text-ink-3">{t("whatsapp.pack.how")}</p>
              </div>
            )
          ) : null}
          {outbox.data ? (
            <div data-testid="whatsapp-outbox">
              <h3 className="mb-1 text-[15px] font-semibold">
                {t("whatsapp.outbox", { count: outbox.data.length })}
              </h3>
              {outbox.data.length > 0 && !run ? (
                <div className="mb-2 flex flex-wrap items-center gap-2">
                  <button type="button" className="btn btn-primary" onClick={startRun} data-testid="whatsapp-one-by-one">
                    <Send size={16} aria-hidden="true" />
                    {t("whatsapp.oneByOne")}
                  </button>
                  <span className="text-[12.5px] text-ink-2">{t("whatsapp.oneByOneHint")}</span>
                </div>
              ) : null}
              {run && current ? (
                <div className="mb-2 rounded-xl border border-brand bg-brand/5 p-3" data-testid="whatsapp-run" aria-live="polite">
                  <p className="text-sm font-semibold">
                    {t("whatsapp.progress", { done: run.done, total: run.total })} ·{" "}
                    {current.recipientName ?? current.phone}
                  </p>
                  <div className="mt-2 flex flex-wrap gap-2">
                    <button
                      type="button"
                      className="btn btn-primary"
                      onClick={() => advance(true)}
                      disabled={busy === current.id}
                      data-testid="whatsapp-sent-next"
                    >
                      <Check size={16} aria-hidden="true" />
                      {t("whatsapp.sentNext")}
                    </button>
                    <button type="button" className="btn" onClick={() => advance(false)} disabled={busy === current.id}>
                      <SkipForward size={16} aria-hidden="true" />
                      {t("whatsapp.skip")}
                    </button>
                    <button type="button" className="btn" onClick={() => openInWhatsApp(current.id)}>
                      <Send size={16} aria-hidden="true" />
                      {t("whatsapp.open")}
                    </button>
                    <button type="button" className="btn" onClick={() => setRun(null)}>
                      <Square size={16} aria-hidden="true" />
                      {t("whatsapp.stop")}
                    </button>
                  </div>
                </div>
              ) : null}
              {outbox.data.length === 0 ? (
                <p className="text-sm text-ink-3">{t("whatsapp.outboxEmpty")}</p>
              ) : (
                <ul className="flex flex-col gap-2">
                  {outbox.data.map((item) => (
                    <li key={item.id} className="rounded-xl border border-line p-3">
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <span className="text-sm">
                          <b>{item.recipientName ?? item.phone}</b>
                          <span className="text-ink-3"> · {item.phone}</span>
                          {item.about ? <span className="text-ink-3"> · {item.about}</span> : null}
                          <span className="text-ink-3"> · {formatDateTime(item.createdAt, locale)}</span>
                        </span>
                        <span className="flex gap-1.5">
                          <a
                            className="btn btn-primary btn-sm"
                            href={waLink(item.phone, item.text)}
                            target="_blank"
                            rel="noopener noreferrer"
                          >
                            <Send size={15} aria-hidden="true" />
                            {t("whatsapp.open")}
                          </a>
                          <button
                            type="button"
                            className="btn btn-sm"
                            disabled={busy === item.id}
                            onClick={() => markSent(item.id)}
                          >
                            <Check size={15} aria-hidden="true" />
                            {t("whatsapp.markSent")}
                          </button>
                        </span>
                      </div>
                      <p className="mt-1.5 whitespace-pre-line text-[13px] text-ink-2">{item.text}</p>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          ) : null}
        </>
      )}
    </section>
  );
}

/** Super Admin, on a school's account: its WhatsApp choice and balance, and adding a pack it bought. */
export function PlatformWhatsAppCard({ tenantId }: { tenantId: string }) {
  const { t } = useI18n();
  const { toast } = useToast();
  const settings = useApiData(`platform:whatsapp:${tenantId}`, () => whatsAppApi.platform(tenantId));
  const [count, setCount] = useState("1000");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const add = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const messages = Number.parseInt(count, 10);
    if (!Number.isFinite(messages) || messages < 1) return setError(t("whatsapp.platform.count"));
    setBusy(true);
    setError(null);
    try {
      await whatsAppApi.addCredits(tenantId, messages);
      toast(t("whatsapp.platform.added", { count: messages.toLocaleString("en-IN") }));
      settings.reload();
    } catch (caught) {
      setError(errorMessage(toApiError(caught), t));
    } finally {
      setBusy(false);
    }
  };
  return (
    <section className="card flex flex-col gap-3" aria-labelledby="platform-whatsapp" data-testid="platform-whatsapp">
      <div className="card-head mb-0">
        <h2 id="platform-whatsapp">{t("whatsapp.title")}</h2>
      </div>
      {settings.error && !settings.data ? (
        <ErrorState error={settings.error} onRetry={settings.reload} />
      ) : !settings.data ? (
        <LoadingRows rows={2} />
      ) : (
        <>
          <p className="text-sm">
            {t(`whatsapp.mode.${settings.data.mode}`)} ·{" "}
            {t("whatsapp.platform.balance", { count: settings.data.credits.toLocaleString("en-IN") })}
          </p>
          <form className="flex flex-wrap items-end gap-2" onSubmit={add} noValidate>
            <FormAlert message={error} />
            <TextField
              label={t("whatsapp.platform.count")}
              name="messages"
              inputMode="numeric"
              value={count}
              maxLength={7}
              onChange={(e) => setCount(e.target.value)}
            />
            <button type="submit" className="btn btn-primary" disabled={busy}>
              {busy ? t("common.working") : t("whatsapp.platform.add")}
            </button>
          </form>
        </>
      )}
    </section>
  );
}
