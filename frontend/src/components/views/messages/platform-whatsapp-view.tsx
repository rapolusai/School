"use client";

import { Check, X } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { Pill } from "@/components/ui/pill";
import { ErrorState, FormAlert, LoadingRows, PageHead } from "@/components/ui/states";
import { useToast } from "@/components/ui/toast";
import { toApiError } from "@/lib/api";
import { whatsAppApi, type WhatsAppSchoolRow } from "@/lib/direct-pay-api";
import { errorMessage } from "@/lib/error-message";
import { formatDateTime, formatPaise } from "@/lib/format";
import { localeFor, useI18n } from "@/lib/i18n";
import { useApiData } from "@/lib/use-api-data";
import { creditLevel } from "./whatsapp-credits";

/** /app/platform/whatsapp: every school's WhatsApp balance, and the packs schools asked to buy. */
export function PlatformWhatsAppView() {
  const { t, lang } = useI18n();
  const locale = localeFor(lang);
  const { toast } = useToast();
  const rows = useApiData("platform:whatsapp", whatsAppApi.overview);
  const [refs, setRefs] = useState<Record<string, string>>({});
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const markPaid = async (row: WhatsAppSchoolRow) => {
    const pack = row.openPack!;
    const reference = (refs[pack.id] ?? "").trim();
    if (!reference) return setError(t("platformWa.reference"));
    setBusy(pack.id);
    setError(null);
    try {
      await whatsAppApi.packPaid(row.schoolId, pack.id, reference);
      toast(t("platformWa.paid", { pack: pack.messages.toLocaleString("en-IN"), school: row.school }));
      rows.reload();
    } catch (caught) {
      setError(errorMessage(toApiError(caught), t));
    } finally {
      setBusy(null);
    }
  };
  const cancel = async (row: WhatsAppSchoolRow) => {
    setBusy(row.openPack!.id);
    setError(null);
    try {
      await whatsAppApi.platformCancelPack(row.schoolId, row.openPack!.id);
      rows.reload();
    } catch (caught) {
      setError(errorMessage(toApiError(caught), t));
    } finally {
      setBusy(null);
    }
  };

  const data = rows.data ?? [];
  const packs = data.filter((r) => r.openPack).length;
  const low = data.filter((r) => r.mode === "RAPOLUS" && creditLevel(r.credits) !== "ok").length;

  return (
    <div className="flex flex-col gap-4">
      <PageHead eyebrow={t("platformWa.eyebrow")} title={t("platformWa.title")} />
      <p className="text-sm text-ink-2">{t("platformWa.sub")}</p>
      <FormAlert message={error} />
      {rows.error && !rows.data ? (
        <ErrorState error={rows.error} onRetry={rows.reload} />
      ) : !rows.data ? (
        <LoadingRows rows={4} />
      ) : data.length === 0 ? (
        <p className="text-sm text-ink-3">{t("platformWa.none")}</p>
      ) : (
        <>
          <p className="text-sm" data-testid="platform-wa-summary">
            {t("platformWa.summary", { schools: data.length, packs, low })}
          </p>
          <div className="table-wrap">
            <table className="table" data-testid="platform-wa-table">
              <thead>
                <tr>
                  <th>{t("platformWa.school")}</th>
                  <th>{t("platformWa.mode")}</th>
                  <th className="text-right">{t("platformWa.balance")}</th>
                  <th className="text-right">{t("platformWa.used")}</th>
                  <th>{t("platformWa.pack")}</th>
                </tr>
              </thead>
              <tbody>
                {data.map((row) => {
                  const level = creditLevel(row.credits);
                  const tone = row.mode !== "RAPOLUS" ? "neutral" : level === "empty" ? "bad" : level === "low" ? "warn" : "good";
                  return (
                    <tr key={row.schoolId}>
                      <td>
                        <Link className="link" href={`/app/platform/schools/${row.schoolId}`}>
                          {row.school}
                        </Link>
                        <div className="text-[12px] text-ink-3">{t(`status.${row.status}`)}</div>
                      </td>
                      <td>{t(`whatsapp.mode.${row.mode}`)}</td>
                      <td className="text-right">
                        <Pill tone={tone}>{row.credits.toLocaleString("en-IN")}</Pill>
                      </td>
                      <td className="text-right">{row.usedLast30Days.toLocaleString("en-IN")}</td>
                      <td>
                        {row.openPack ? (
                          <div className="flex flex-col gap-1.5" data-testid="platform-wa-pack">
                            <span className="text-[13px]">
                              {t("platformWa.requested", {
                                pack: row.openPack.messages.toLocaleString("en-IN"),
                                price: formatPaise(row.openPack.pricePaise),
                                name: row.openPack.requestedBy,
                                date: formatDateTime(row.openPack.requestedAt, locale),
                              })}
                            </span>
                            <span className="flex flex-wrap items-center gap-1.5">
                              <input
                                className="input h-8 w-40 text-[13px]"
                                aria-label={t("platformWa.reference")}
                                placeholder={t("platformWa.reference")}
                                maxLength={100}
                                value={refs[row.openPack.id] ?? ""}
                                onChange={(e) => setRefs({ ...refs, [row.openPack!.id]: e.target.value })}
                              />
                              <button
                                type="button"
                                className="btn btn-primary btn-sm"
                                disabled={busy === row.openPack.id}
                                onClick={() => markPaid(row)}
                              >
                                <Check size={15} aria-hidden="true" />
                                {t("platformWa.markPaid")}
                              </button>
                              <button
                                type="button"
                                className="btn btn-sm"
                                disabled={busy === row.openPack.id}
                                onClick={() => cancel(row)}
                              >
                                <X size={15} aria-hidden="true" />
                                {t("platformWa.cancel")}
                              </button>
                            </span>
                          </div>
                        ) : (
                          <span className="text-ink-3">—</span>
                        )}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </>
      )}
    </div>
  );
}
