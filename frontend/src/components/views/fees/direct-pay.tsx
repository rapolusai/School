"use client";

import { Building2, Check, Copy, QrCode, Smartphone, X } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { Dialog } from "@/components/ui/dialog";
import { SelectField, TextField } from "@/components/ui/field";
import { Pill } from "@/components/ui/pill";
import { ErrorState, FormAlert, LoadingRows, PageHead } from "@/components/ui/states";
import { useToast } from "@/components/ui/toast";
import { toApiError } from "@/lib/api";
import {
  directPayApi,
  upiLink,
  type ClaimStatus,
  type DirectMode,
  type PaymentClaim,
  type PayOptions,
  type SchoolPaymentSettings,
} from "@/lib/direct-pay-api";
import { errorMessage } from "@/lib/error-message";
import { formatDateTime, formatPaise, formatPlainDate, parseRupees, rupeesInput, todayInIndia } from "@/lib/format";
import { localeFor, useI18n } from "@/lib/i18n";
import { useApiData } from "@/lib/use-api-data";
import { FeesNav } from "./fee-ui";

const STATUS_TONE: Record<ClaimStatus, "warn" | "good" | "bad"> = { PENDING: "warn", CONFIRMED: "good", REJECTED: "bad" };

const EMPTY: SchoolPaymentSettings = {
  upiId: "",
  upiName: "",
  bankAccountName: "",
  bankName: "",
  bankAccountNumber: "",
  bankIfsc: "",
  note: "",
};

/** Fee settings: the school's own UPI ID and bank account, where parents pay fees straight to the school. */
export function PaymentSettingsCard({ canManage }: { canManage: boolean }) {
  const { t } = useI18n();
  const settings = useApiData("fees:payment-settings", directPayApi.settings);
  return (
    <section className="card xl:col-span-2" aria-labelledby="pay-settings-title" data-testid="payment-settings">
      <div className="card-head">
        <div>
          <h2 id="pay-settings-title">{t("fees.direct.settingsTitle")}</h2>
          <p className="mt-1 text-sm text-ink-2">{t("fees.direct.settingsSub")}</p>
        </div>
      </div>
      {settings.error && !settings.data ? (
        <ErrorState error={settings.error} onRetry={settings.reload} />
      ) : !settings.data ? (
        <LoadingRows rows={4} />
      ) : (
        <PaymentSettingsForm
          key={JSON.stringify(settings.data)}
          initial={settings.data}
          canManage={canManage}
          onSaved={settings.reload}
        />
      )}
    </section>
  );
}

function PaymentSettingsForm({
  initial,
  canManage,
  onSaved,
}: {
  initial: SchoolPaymentSettings;
  canManage: boolean;
  onSaved: () => void;
}) {
  const { t } = useI18n();
  const { toast } = useToast();
  const [values, setValues] = useState<SchoolPaymentSettings>({ ...EMPTY, ...strip(initial) });
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const set = (key: keyof SchoolPaymentSettings, value: string) => setValues((v) => ({ ...v, [key]: value }));
  const field = (key: keyof SchoolPaymentSettings, label: string, hint?: string, maxLength = 100) => (
    <TextField
      label={label}
      name={key}
      hint={hint}
      value={(values[key] as string | null) ?? ""}
      maxLength={maxLength}
      disabled={!canManage}
      onChange={(e) => set(key, e.target.value)}
    />
  );
  const save = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setSaving(true);
    setError(null);
    try {
      await directPayApi.saveSettings(values);
      toast(t("fees.direct.saved"));
      onSaved();
    } catch (caught) {
      setError(errorMessage(toApiError(caught), t));
    } finally {
      setSaving(false);
    }
  };
  return (
    <form method="post" className="flex flex-col gap-3.5" onSubmit={save} noValidate>
      <FormAlert message={error} />
      {initial.onlineGateway === false ? (
        <p className="text-[13px] text-ink-2" data-testid="online-off">
          {t("fees.direct.onlineOff")}
        </p>
      ) : null}
      <div className="grid2">
        {field("upiId", t("fees.direct.upiId"), t("fees.direct.upiIdHint"))}
        {field("upiName", t("fees.direct.upiName"))}
      </div>
      <div className="grid2">
        {field("bankAccountName", t("fees.direct.accountName"))}
        {field("bankName", t("fees.direct.bankName"))}
        {field("bankAccountNumber", t("fees.direct.accountNumber"), undefined, 30)}
        {field("bankIfsc", t("fees.direct.ifsc"), t("fees.direct.ifscHint"), 11)}
      </div>
      {field("note", t("fees.direct.note"), t("fees.direct.noteHint"), 300)}
      {canManage ? (
        <div>
          <button type="submit" className="btn btn-primary" disabled={saving}>
            {saving ? t("common.working") : t("fees.direct.save")}
          </button>
        </div>
      ) : null}
    </form>
  );
}

function strip(s: SchoolPaymentSettings): SchoolPaymentSettings {
  const out = { ...EMPTY };
  for (const key of Object.keys(EMPTY) as (keyof SchoolPaymentSettings)[]) {
    (out as Record<string, unknown>)[key] = s[key] ?? "";
  }
  return out;
}

/** Parent: pay the school's own UPI or bank account, then tell the school with the UPI or bank reference. */
export function PayTheSchool({
  studentId,
  studentName,
  balancePaise,
  options,
}: {
  studentId: string;
  studentName: string;
  balancePaise: number;
  options: PayOptions;
}) {
  const { t, lang } = useI18n();
  const locale = localeFor(lang);
  const { toast } = useToast();
  const claims = useApiData(`me:child-claims:${studentId}`, () => directPayApi.childClaims(studentId));
  const hasUpi = Boolean(options.upiId);
  const hasBank = Boolean(options.bankAccountNumber);
  const [mode, setMode] = useState<DirectMode>(hasUpi ? "UPI" : "BANK_TRANSFER");
  const [amount, setAmount] = useState(rupeesInput(balancePaise));
  const [reference, setReference] = useState("");
  const [paidOn, setPaidOn] = useState(todayInIndia());
  const [error, setError] = useState<string | null>(null);
  const [sending, setSending] = useState(false);
  if (!hasUpi && !hasBank) {
    return options.online ? null : (
      <section className="card" data-testid="pay-at-school">
        <p className="text-sm text-ink-2">{t("fees.direct.payAtSchool")}</p>
      </section>
    );
  }
  const amountPaise = parseRupees(amount) ?? 0;
  const copy = async (text: string) => {
    try {
      await navigator.clipboard.writeText(text);
      toast(t("fees.direct.copied"));
    } catch {
      /* Nothing to do: the text stays on screen. */
    }
  };
  const submit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setError(null);
    if (amountPaise < 100) return setError(t("fees.direct.amountNeeded"));
    if (reference.trim().length < 4) return setError(t("fees.direct.referenceNeeded"));
    setSending(true);
    try {
      await directPayApi.claim(studentId, { amountPaise, mode, reference: reference.trim(), paidOn });
      toast(t("fees.direct.claimSent"));
      setReference("");
      claims.reload();
    } catch (caught) {
      setError(errorMessage(toApiError(caught), t));
    } finally {
      setSending(false);
    }
  };
  const upi = hasUpi
    ? upiLink(options.upiId as string, options.upiName, amountPaise || balancePaise, `Fees ${studentName}`)
    : null;
  return (
    <section className="card flex flex-col gap-4" aria-labelledby="pay-school" data-testid="pay-the-school">
      <div className="card-head mb-0">
        <div>
          <h2 id="pay-school">{t("fees.direct.payTitle")}</h2>
          <p className="mt-1 text-sm text-ink-2">{t("fees.direct.paySub")}</p>
        </div>
      </div>
      <div className="grid gap-3 md:grid-cols-2">
        {hasUpi ? (
          <div className="rounded-xl border border-line p-3.5" data-testid="pay-upi">
            <p className="flex items-center gap-2 font-semibold">
              <QrCode size={18} aria-hidden="true" />
              {t("fees.direct.byUpi")}
            </p>
            <p className="mt-2 text-sm">
              <span className="num font-semibold">{options.upiId}</span>
              {options.upiName ? <span className="text-ink-2"> · {options.upiName}</span> : null}
              <button type="button" className="btn btn-ghost btn-sm ml-1" onClick={() => copy(options.upiId as string)}>
                <Copy size={14} aria-hidden="true" />
                <span className="sr-only">{t("fees.direct.copy")}</span>
              </button>
            </p>
            {upi ? (
              <a href={upi} className="btn btn-primary btn-sm mt-2" data-testid="upi-link">
                <Smartphone size={16} aria-hidden="true" />
                {t("fees.direct.openUpi", { amount: formatPaise(amountPaise || balancePaise) })}
              </a>
            ) : null}
            <p className="mt-2 text-[12.5px] text-ink-3">{t("fees.direct.upiHint")}</p>
          </div>
        ) : null}
        {hasBank ? (
          <div className="rounded-xl border border-line p-3.5" data-testid="pay-bank">
            <p className="flex items-center gap-2 font-semibold">
              <Building2 size={18} aria-hidden="true" />
              {t("fees.direct.byBank")}
            </p>
            <dl className="kv mt-2 text-sm">
              <dt>{t("fees.direct.accountName")}</dt>
              <dd>{options.bankAccountName}</dd>
              <dt>{t("fees.direct.accountNumber")}</dt>
              <dd className="num">
                {options.bankAccountNumber}
                <button
                  type="button"
                  className="btn btn-ghost btn-sm ml-1"
                  onClick={() => copy(options.bankAccountNumber as string)}
                >
                  <Copy size={14} aria-hidden="true" />
                  <span className="sr-only">{t("fees.direct.copy")}</span>
                </button>
              </dd>
              <dt>{t("fees.direct.ifsc")}</dt>
              <dd className="num">{options.bankIfsc}</dd>
              {options.bankName ? (
                <>
                  <dt>{t("fees.direct.bankName")}</dt>
                  <dd>{options.bankName}</dd>
                </>
              ) : null}
            </dl>
          </div>
        ) : null}
      </div>
      {options.note ? <p className="text-[13px] text-ink-2">{options.note}</p> : null}

      <form method="post" className="flex flex-col gap-3" onSubmit={submit} noValidate data-testid="claim-form">
        <h3 className="text-[15px] font-semibold">{t("fees.direct.claimTitle")}</h3>
        <FormAlert message={error} />
        <div className="grid2">
          <TextField
            label={t("fees.direct.amount")}
            name="amount"
            inputMode="decimal"
            value={amount}
            onChange={(e) => setAmount(e.target.value)}
          />
          <SelectField
            label={t("fees.direct.paidBy")}
            name="mode"
            value={mode}
            onChange={(e) => setMode(e.target.value as DirectMode)}
            options={[
              ...(hasUpi ? [{ value: "UPI", label: t("fees.mode.UPI") }] : []),
              ...(hasBank ? [{ value: "BANK_TRANSFER", label: t("fees.mode.BANK_TRANSFER") }] : []),
            ]}
          />
          <TextField
            label={t(mode === "UPI" ? "fees.direct.utr" : "fees.direct.bankRef")}
            hint={t("fees.direct.refHint")}
            name="reference"
            value={reference}
            maxLength={100}
            onChange={(e) => setReference(e.target.value)}
          />
          <TextField
            label={t("fees.direct.paidOn")}
            name="paidOn"
            type="date"
            value={paidOn}
            max={todayInIndia()}
            onChange={(e) => setPaidOn(e.target.value)}
          />
        </div>
        <div>
          <button type="submit" className="btn btn-primary" disabled={sending}>
            <Check size={16} aria-hidden="true" />
            {sending ? t("common.working") : t("fees.direct.claimSend")}
          </button>
        </div>
      </form>

      {claims.data && claims.data.length ? (
        <div data-testid="my-claims">
          <h3 className="mb-2 text-[15px] font-semibold">{t("fees.direct.myClaims")}</h3>
          <ul className="flex flex-col gap-2">
            {claims.data.map((c) => (
              <li key={c.id} className="flex flex-wrap items-center gap-2 text-sm">
                <Pill tone={STATUS_TONE[c.status]} dot>
                  {t(`fees.direct.status.${c.status}`)}
                </Pill>
                <span className="num font-semibold">{formatPaise(c.amountPaise)}</span>
                <span className="text-ink-2">
                  {t(`fees.mode.${c.mode}`)} · {c.reference} · {formatPlainDate(c.paidOn, locale)}
                </span>
                {c.status === "REJECTED" && c.rejectReason ? (
                  <span className="text-bad">{c.rejectReason}</span>
                ) : null}
                {c.receiptId ? (
                  <Link className="link" href={`/app/children/${studentId}/fees/receipts/${c.receiptId}`}>
                    {c.receiptNo}
                  </Link>
                ) : null}
              </li>
            ))}
          </ul>
        </div>
      ) : null}
    </section>
  );
}

/** /app/fees/payments: payments parents say they made to the school's account, for the accountant to check. */
export function PaymentClaimsView() {
  const { t, lang } = useI18n();
  const locale = localeFor(lang);
  const { toast } = useToast();
  const [showAll, setShowAll] = useState(false);
  const claims = useApiData(`fees:claims:${showAll}`, () => directPayApi.claims(!showAll));
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [rejecting, setRejecting] = useState<PaymentClaim | null>(null);
  const [reason, setReason] = useState("");

  const confirm = async (claim: PaymentClaim) => {
    setBusy(claim.id);
    setError(null);
    try {
      const receipt = await directPayApi.confirm(claim.id);
      toast(t("fees.direct.confirmed", { number: receipt.receiptNo }));
      claims.reload();
    } catch (caught) {
      setError(errorMessage(toApiError(caught), t));
    } finally {
      setBusy(null);
    }
  };
  const reject = async () => {
    if (!rejecting || reason.trim().length < 3) return;
    setBusy(rejecting.id);
    setError(null);
    try {
      await directPayApi.reject(rejecting.id, reason.trim());
      toast(t("fees.direct.rejected"));
      setRejecting(null);
      setReason("");
      claims.reload();
    } catch (caught) {
      setError(errorMessage(toApiError(caught), t));
    } finally {
      setBusy(null);
    }
  };

  return (
    <>
      <PageHead eyebrow={t("fees.eyebrow")} title={t("fees.direct.claimsTitle")} />
      <FeesNav />
      <section className="card" aria-labelledby="claims-list" data-testid="payment-claims">
        <div className="card-head">
          <div>
            <h2 id="claims-list">{t(showAll ? "fees.direct.allClaims" : "fees.direct.pendingClaims")}</h2>
            <p className="mt-1 text-sm text-ink-2">{t("fees.direct.claimsSub")}</p>
          </div>
          <label className="flex items-center gap-2 text-sm">
            <input type="checkbox" checked={showAll} onChange={(e) => setShowAll(e.target.checked)} />
            {t("fees.direct.showAll")}
          </label>
        </div>
        <FormAlert message={error} />
        {claims.error && !claims.data ? (
          <ErrorState error={claims.error} onRetry={claims.reload} />
        ) : !claims.data ? (
          <LoadingRows rows={4} />
        ) : claims.data.length === 0 ? (
          <p className="empty">{t("fees.direct.noClaims")}</p>
        ) : (
          <div className="table-wrap">
            <table className="table">
              <caption className="sr-only">{t("fees.direct.claimsTitle")}</caption>
              <thead>
                <tr>
                  <th scope="col">{t("fees.direct.student")}</th>
                  <th scope="col" className="text-right">
                    {t("fees.direct.amount")}
                  </th>
                  <th scope="col">{t("fees.direct.paidBy")}</th>
                  <th scope="col">{t("fees.direct.reference")}</th>
                  <th scope="col">{t("fees.direct.paidOn")}</th>
                  <th scope="col">{t("fees.direct.statusCol")}</th>
                  <th scope="col">
                    <span className="sr-only">{t("fees.direct.actions")}</span>
                  </th>
                </tr>
              </thead>
              <tbody>
                {claims.data.map((c) => (
                  <tr key={c.id}>
                    <td>
                      <b>{c.studentName}</b>
                      <div className="text-[12.5px] text-ink-3">
                        {[c.classLabel, c.admissionNo, c.claimedByName].filter(Boolean).join(" · ")}
                      </div>
                    </td>
                    <td className="num text-right font-semibold">{formatPaise(c.amountPaise)}</td>
                    <td>{t(`fees.mode.${c.mode}`)}</td>
                    <td className="num">{c.reference}</td>
                    <td>
                      {formatPlainDate(c.paidOn, locale)}
                      <div className="text-[12px] text-ink-3">{formatDateTime(c.claimedAt, locale)}</div>
                    </td>
                    <td>
                      <Pill tone={STATUS_TONE[c.status]} dot>
                        {t(`fees.direct.status.${c.status}`)}
                      </Pill>
                      {c.rejectReason ? <div className="text-[12px] text-bad">{c.rejectReason}</div> : null}
                      {c.receiptId ? (
                        <Link className="link text-[12.5px]" href={`/app/fees/receipts/${c.receiptId}`}>
                          {c.receiptNo}
                        </Link>
                      ) : null}
                    </td>
                    <td className="whitespace-nowrap">
                      {c.status === "PENDING" ? (
                        <div className="flex gap-1.5">
                          <button
                            type="button"
                            className="btn btn-primary btn-sm"
                            disabled={busy === c.id}
                            onClick={() => confirm(c)}
                          >
                            <Check size={15} aria-hidden="true" />
                            {t("fees.direct.confirm")}
                          </button>
                          <button
                            type="button"
                            className="btn btn-sm"
                            disabled={busy === c.id}
                            onClick={() => setRejecting(c)}
                          >
                            <X size={15} aria-hidden="true" />
                            {t("fees.direct.reject")}
                          </button>
                        </div>
                      ) : null}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
      <Dialog
        open={rejecting !== null}
        onClose={() => setRejecting(null)}
        title={t("fees.direct.rejectTitle")}
        description={rejecting ? `${rejecting.studentName} · ${formatPaise(rejecting.amountPaise)} · ${rejecting.reference}` : undefined}
      >
        <div className="flex flex-col gap-3">
          <TextField
            label={t("fees.direct.rejectReason")}
            name="reason"
            value={reason}
            maxLength={300}
            onChange={(e) => setReason(e.target.value)}
          />
          <div className="flex justify-end gap-2">
            <button type="button" className="btn" onClick={() => setRejecting(null)}>
              {t("common.cancel")}
            </button>
            <button
              type="button"
              className="btn btn-danger"
              disabled={reason.trim().length < 3 || busy !== null}
              onClick={reject}
            >
              {t("fees.direct.reject")}
            </button>
          </div>
        </div>
      </Dialog>
    </>
  );
}
