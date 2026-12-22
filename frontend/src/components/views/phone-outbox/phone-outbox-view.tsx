"use client";

import { Check, ChevronLeft, ChevronRight, Copy, Info, MessageCircle, Settings, X } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { notifyPhoneOutboxChanged } from "@/components/shell/phone-outbox-badge";
import { ConfirmDialog } from "@/components/ui/confirm-dialog";
import { ErrorState, LoadingRows, PageHead } from "@/components/ui/states";
import { useToast } from "@/components/ui/toast";
import { toApiError } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { errorMessage } from "@/lib/error-message";
import { formatDateTime } from "@/lib/format";
import { localeFor, plural, translateOr, useI18n } from "@/lib/i18n";
import { notificationsApi } from "@/lib/notifications-api";
import { hasPermission, PERMISSIONS } from "@/lib/permissions";
import type { OutboxRow } from "@/lib/types";
import { useApiData } from "@/lib/use-api-data";

export const OUTBOX_PAGE_SIZE = 25;

/**
 * "Send from your phone" (messages.send), for schools in Own phone mode: each waiting WhatsApp message opens in
 * WhatsApp on this phone or computer with the parent's number and the text filled in (a wa.me link). The member of
 * staff presses Send there, then taps Done here; or skips it.
 */
export function PhoneOutboxView() {
  const { t } = useI18n();
  const { me } = useAuth();
  const { toast } = useToast();
  const [template, setTemplate] = useState("");
  const [page, setPage] = useState(0);
  const [opened, setOpened] = useState<Set<string>>(new Set());
  const [busy, setBusy] = useState<string | null>(null);
  const [confirmSkipAll, setConfirmSkipAll] = useState(false);

  const outbox = useApiData(`phone-outbox:${template}:${page}`, () =>
    notificationsApi.listOutbox(template || undefined, page, OUTBOX_PAGE_SIZE),
  );
  const data = outbox.data;
  const rows = data?.items ?? [];
  const allWaiting = data ? Object.values(data.byTemplate).reduce((a, b) => a + b, 0) : 0;
  const lastPage = data ? Math.max(0, Math.ceil(data.total / data.size) - 1) : 0;

  const changed = () => {
    outbox.reload();
    notifyPhoneOutboxChanged();
  };

  const act = async (row: OutboxRow, action: "sent" | "skip") => {
    if (busy) return;
    setBusy(row.id);
    try {
      if (action === "sent") await notificationsApi.markOutboxSent(row.id);
      else await notificationsApi.skipOutbox(row.id);
      toast(t(action === "sent" ? "outbox.sent" : "outbox.skipped"));
    } catch (caught) {
      const error = toApiError(caught);
      toast(error.status === 409 ? t("outbox.gone") : errorMessage(error, t));
    } finally {
      setBusy(null);
      changed();
    }
  };

  const copy = async (row: OutboxRow) => {
    try {
      await navigator.clipboard.writeText(row.body);
      toast(t("outbox.copied"));
    } catch {
      /* Clipboard refused (an old browser): the text stays on screen to copy by hand. */
    }
  };

  return (
    <>
      <PageHead
        eyebrow={data ? plural(t, "outbox.eyebrow", allWaiting) : t("common.loading")}
        title={t("outbox.title")}
        actions={
          hasPermission(me, PERMISSIONS.settingsManage) ? (
            <Link href="/app/attendance/settings" className="btn">
              <Settings size={18} aria-hidden="true" />
              {t("outbox.changeMode")}
            </Link>
          ) : null
        }
      />

      {data && data.mode !== "OWN_PHONE" ? (
        <div className="alert alert-info" data-testid="outbox-mode-note">
          <Info size={18} aria-hidden="true" className="mt-0.5 flex-none" />
          <span>{t(data.mode === "OFF" ? "outbox.modeOff" : "outbox.modeAutomatic")}</span>
        </div>
      ) : (
        <div className="alert alert-info">
          <MessageCircle size={18} aria-hidden="true" className="mt-0.5 flex-none" />
          <span>{t("outbox.how")}</span>
        </div>
      )}

      <section className="card">
        {data && allWaiting > 0 ? (
          <div className="toolbar">
            <div className="stage-filter mb-0" role="group" aria-label={t("outbox.filter")}>
              <button
                type="button"
                className="chip"
                aria-pressed={template === ""}
                onClick={() => {
                  setTemplate("");
                  setPage(0);
                }}
              >
                {t("outbox.filter.all", { count: allWaiting })}
              </button>
              {Object.entries(data.byTemplate).map(([key, count]) => (
                <button
                  key={key}
                  type="button"
                  className="chip"
                  aria-pressed={template === key}
                  onClick={() => {
                    setTemplate(key);
                    setPage(0);
                  }}
                >
                  {translateOr(t, `messages.template.${key}`, key)} ({count})
                </button>
              ))}
            </div>
            <button type="button" className="btn btn-sm ml-auto" onClick={() => setConfirmSkipAll(true)}>
              <X size={16} aria-hidden="true" />
              {t("outbox.skipAll")}
            </button>
          </div>
        ) : null}

        {outbox.error && !data ? (
          <ErrorState error={outbox.error} onRetry={outbox.reload} />
        ) : !data ? (
          <LoadingRows rows={4} />
        ) : rows.length === 0 ? (
          <p className="empty" data-testid="outbox-empty">
            {t("outbox.empty")}
          </p>
        ) : (
          <div aria-busy={outbox.loading}>
            <ul className="outbox-list" data-testid="outbox-list">
              {rows.map((row) => (
                <OutboxItem
                  key={row.id}
                  row={row}
                  opened={opened.has(row.id)}
                  busy={busy === row.id}
                  onOpen={() => setOpened((prev) => new Set(prev).add(row.id))}
                  onSent={() => act(row, "sent")}
                  onSkip={() => act(row, "skip")}
                  onCopy={() => copy(row)}
                />
              ))}
            </ul>
            {data.total > data.size ? (
              <div className="pager">
                <span>
                  {t("students.showing", {
                    first: data.page * data.size + 1,
                    last: data.page * data.size + rows.length,
                    total: data.total,
                  })}
                </span>
                <div className="flex gap-2">
                  <button
                    type="button"
                    className="btn btn-sm"
                    onClick={() => setPage((p) => Math.max(0, p - 1))}
                    disabled={page === 0}
                  >
                    <ChevronLeft size={16} aria-hidden="true" />
                    {t("common.previous")}
                  </button>
                  <button
                    type="button"
                    className="btn btn-sm"
                    onClick={() => setPage((p) => Math.min(lastPage, p + 1))}
                    disabled={page >= lastPage}
                  >
                    {t("common.next")}
                    <ChevronRight size={16} aria-hidden="true" />
                  </button>
                </div>
              </div>
            ) : null}
          </div>
        )}
      </section>

      <ConfirmDialog
        open={confirmSkipAll}
        title={t("outbox.skipAll.title")}
        body={plural(t, "outbox.skipAll.body", template ? (data?.byTemplate[template] ?? 0) : allWaiting)}
        confirmLabel={t("outbox.skipAll")}
        onClose={() => setConfirmSkipAll(false)}
        onConfirm={async () => {
          const result = await notificationsApi.skipAllOutbox(template || undefined);
          setConfirmSkipAll(false);
          setTemplate("");
          setPage(0);
          toast(plural(t, "outbox.skippedAll", result.skipped));
          changed();
        }}
      />
    </>
  );
}

function OutboxItem({
  row,
  opened,
  busy,
  onOpen,
  onSent,
  onSkip,
  onCopy,
}: {
  row: OutboxRow;
  opened: boolean;
  busy: boolean;
  onOpen: () => void;
  onSent: () => void;
  onSkip: () => void;
  onCopy: () => void;
}) {
  const { t, lang } = useI18n();
  const locale = localeFor(lang);
  const who = row.recipientName ?? row.phone;
  return (
    <li className="outbox-item" data-testid="outbox-item">
      <div className="flex flex-wrap items-baseline justify-between gap-x-3 gap-y-1">
        <div className="min-w-0">
          <b className="block font-semibold">{who}</b>
          <span className="block text-[13px] text-ink-3">
            <span className="num">{row.phone}</span>
            {row.relatedLabel ? ` · ${row.relatedLabel}` : ""}
          </span>
        </div>
        <span className="text-[12.5px] text-ink-3">
          {translateOr(t, `messages.template.${row.templateKey}`, row.templateKey)} ·{" "}
          {formatDateTime(row.createdAt, locale)}
        </span>
      </div>
      <p className="msg-body mt-2" lang={row.language}>
        {row.body}
      </p>
      <div className="mt-3 flex flex-wrap items-center gap-2">
        <a
          href={row.waLink}
          target="_blank"
          rel="noopener noreferrer"
          className={`btn btn-wa${opened ? "" : " btn-wa-primary"}`}
          onClick={onOpen}
          aria-label={`${t("outbox.send")}: ${who}`}
        >
          <MessageCircle size={18} aria-hidden="true" />
          {opened ? t("outbox.sendAgain") : t("outbox.send")}
        </a>
        <button
          type="button"
          className={`btn${opened ? " btn-primary" : ""}`}
          onClick={onSent}
          disabled={busy}
          aria-label={`${t("outbox.done")}: ${who}`}
        >
          <Check size={18} aria-hidden="true" />
          {t("outbox.done")}
        </button>
        <button type="button" className="btn btn-ghost" onClick={onCopy} aria-label={`${t("outbox.copy")}: ${who}`}>
          <Copy size={16} aria-hidden="true" />
          <span className="hidden sm:inline">{t("outbox.copy")}</span>
        </button>
        <button
          type="button"
          className="btn btn-ghost ml-auto"
          onClick={onSkip}
          disabled={busy}
          aria-label={`${t("outbox.skip")}: ${who}`}
        >
          {t("outbox.skip")}
        </button>
      </div>
      {opened ? <p className="mt-2 text-[12.5px] text-ink-3">{t("outbox.afterOpen")}</p> : null}
    </li>
  );
}
