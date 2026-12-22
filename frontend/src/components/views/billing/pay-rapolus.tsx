"use client";

import { Building2, Check, Copy, QrCode as QrIcon, Send, Smartphone, X } from "lucide-react";
import { useState } from "react";
import { QrCode } from "@/components/views/certificates/certificate-document";
import { Dialog } from "@/components/ui/dialog";
import { SelectField, TextField } from "@/components/ui/field";
import { Pill } from "@/components/ui/pill";
import { FormAlert } from "@/components/ui/states";
import { useToast } from "@/components/ui/toast";
import { toApiError } from "@/lib/api";
import {
  billingApi,
  platformBillingApi,
  type BillingClaim,
  type BillingClaimMode,
  type BillingClaimStatus,
  type PayTo,
} from "@/lib/billing-api";
import { upiLink } from "@/lib/direct-pay-api";
import { errorMessage } from "@/lib/error-message";
import { formatDateTime, formatPaise, formatPlainDate, parseRupees, rupeesInput, todayInIndia } from "@/lib/format";
import { localeFor, useI18n } from "@/lib/i18n";

const STATUS_TONE: Record<BillingClaimStatus, "warn" | "good" | "bad"> = {
  PENDING: "warn",
  CONFIRMED: "good",
  REJECTED: "bad",
};

type PayableInvoice = { id: string; invoiceNo: string; balancePaise: number };

async function copyText(text: string): Promise<boolean> {
  try {
    await navigator.clipboard.writeText(text);
    return true;
  } catch {
    return false;
  }
}

/**
 * On a Rapolus invoice the school still owes: Rapolus's UPI ID (with a QR code to scan and a button that opens the
 * phone's UPI app, amount and invoice number filled in) and bank account, then "I have paid" to send the UTR.
 */
export function PayRapolus({
  invoice,
  payTo,
  claims,
  canClaim,
  onSent,
}: {
  invoice: PayableInvoice;
  payTo: PayTo | null;
  claims: BillingClaim[];
  canClaim: boolean;
  onSent: () => void;
}) {
  const { t } = useI18n();
  const { toast } = useToast();
  const [claiming, setClaiming] = useState(false);
  const waiting = claims.find((c) => c.invoiceId === invoice.id && c.status === "PENDING") ?? null;
  if (!payTo) {
    return (
      <p className="alert alert-info no-print" data-testid="pay-rapolus-contact">
        {t("billing.direct.contact")}
      </p>
    );
  }
  const copy = async (text: string) => {
    if (await copyText(text)) toast(t("fees.direct.copied"));
  };
  const note = `Rapolus ${invoice.invoiceNo}`;
  const upi = payTo.upiId ? upiLink(payTo.upiId, payTo.upiName, invoice.balancePaise, note) : null;
  return (
    <section className="card no-print flex flex-col gap-4" aria-labelledby="pay-rapolus" data-testid="pay-rapolus">
      <div className="card-head mb-0">
        <div>
          <h2 id="pay-rapolus">{t("billing.direct.title", { amount: formatPaise(invoice.balancePaise) })}</h2>
          <p className="mt-1 text-sm text-ink-2">{t("billing.direct.sub", { number: invoice.invoiceNo })}</p>
        </div>
      </div>
      <div className="grid gap-3 md:grid-cols-2">
        {upi ? (
          <div className="rounded-xl border border-line p-3.5" data-testid="pay-rapolus-upi">
            <p className="flex items-center gap-2 font-semibold">
              <QrIcon size={18} aria-hidden="true" />
              {t("fees.direct.byUpi")}
            </p>
            <div className="mt-2 flex flex-col gap-3 sm:flex-row sm:items-start">
              <div className="self-start rounded-lg border border-line bg-white p-1.5">
                <QrCode value={upi} size={132} label={t("billing.direct.qr")} />
              </div>
              <div className="min-w-0 flex-1 text-sm">
                <p>
                  <span className="num break-all font-semibold">{payTo.upiId}</span>
                  <button type="button" className="btn btn-ghost btn-sm ml-1" onClick={() => copy(payTo.upiId as string)}>
                    <Copy size={14} aria-hidden="true" />
                    <span className="sr-only">{t("fees.direct.copy")}</span>
                  </button>
                </p>
                {payTo.upiName ? <p className="text-ink-2">{payTo.upiName}</p> : null}
                <a href={upi} className="btn btn-primary btn-sm mt-2 max-w-full whitespace-normal md:hidden" data-testid="pay-rapolus-upi-link">
                  <Smartphone size={16} aria-hidden="true" />
                  {t("fees.direct.openUpi", { amount: formatPaise(invoice.balancePaise) })}
                </a>
                <p className="mt-2 text-[12.5px] text-ink-3">{t("billing.direct.qrHint")}</p>
              </div>
            </div>
          </div>
        ) : null}
        {payTo.bankAccountNumber ? (
          <div className="rounded-xl border border-line p-3.5" data-testid="pay-rapolus-bank">
            <p className="flex items-center gap-2 font-semibold">
              <Building2 size={18} aria-hidden="true" />
              {t("fees.direct.byBank")}
            </p>
            <dl className="kv mt-2 text-sm">
              {payTo.bankAccountName ? (
                <>
                  <dt>{t("fees.direct.accountName")}</dt>
                  <dd>{payTo.bankAccountName}</dd>
                </>
              ) : null}
              <dt>{t("fees.direct.accountNumber")}</dt>
              <dd className="num">
                {payTo.bankAccountNumber}
                <button
                  type="button"
                  className="btn btn-ghost btn-sm ml-1"
                  onClick={() => copy(payTo.bankAccountNumber as string)}
                >
                  <Copy size={14} aria-hidden="true" />
                  <span className="sr-only">{t("fees.direct.copy")}</span>
                </button>
              </dd>
              <dt>{t("fees.direct.ifsc")}</dt>
              <dd className="num">{payTo.bankIfsc}</dd>
              {payTo.bankName ? (
                <>
                  <dt>{t("fees.direct.bankName")}</dt>
                  <dd>{payTo.bankName}</dd>
                </>
              ) : null}
            </dl>
            <p className="mt-2 text-[12.5px] text-ink-3">{t("billing.direct.bankHint", { number: invoice.invoiceNo })}</p>
          </div>
        ) : null}
      </div>
      {waiting ? (
        <p className="alert alert-warn" role="status" data-testid="pay-rapolus-waiting">
          {t("billing.direct.waiting", {
            amount: formatPaise(waiting.amountPaise),
            reference: waiting.reference,
          })}
        </p>
      ) : canClaim ? (
        <div className="flex flex-wrap items-center gap-3">
          <button type="button" className="btn btn-primary" onClick={() => setClaiming(true)} data-testid="pay-rapolus-claim">
            <Send size={16} aria-hidden="true" />
            {t("billing.direct.claimButton")}
          </button>
          <span className="text-[13px] text-ink-3">{t("billing.direct.claimHint")}</span>
        </div>
      ) : null}
      {claiming ? (
        <ClaimDialog
          invoice={invoice}
          payTo={payTo}
          onClose={() => setClaiming(false)}
          onSent={() => {
            setClaiming(false);
            toast(t("billing.direct.sent"));
            onSent();
          }}
        />
      ) : null}
    </section>
  );
}

function ClaimDialog({
  invoice,
  payTo,
  onClose,
  onSent,
}: {
  invoice: PayableInvoice;
  payTo: PayTo;
  onClose: () => void;
  onSent: () => void;
}) {
  const { t } = useI18n();
  const modes: BillingClaimMode[] = [
    ...(payTo.upiId ? (["UPI"] as const) : []),
    ...(payTo.bankAccountNumber ? (["BANK_TRANSFER"] as const) : []),
  ];
  const [amount, setAmount] = useState(rupeesInput(invoice.balancePaise));
  const [mode, setMode] = useState<BillingClaimMode>(modes[0] ?? "UPI");
  const [reference, setReference] = useState("");
  const [paidOn, setPaidOn] = useState(todayInIndia());
  const [note, setNote] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [sending, setSending] = useState(false);
  const submit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setError(null);
    const amountPaise = parseRupees(amount) ?? 0;
    if (amountPaise < 100) return setError(t("fees.direct.amountNeeded"));
    if (reference.trim().length < 4) return setError(t("fees.direct.referenceNeeded"));
    setSending(true);
    try {
      await billingApi.claim(invoice.id, {
        amountPaise,
        mode,
        reference: reference.trim(),
        paidOn,
        note: note.trim() || undefined,
      });
      onSent();
    } catch (caught) {
      setError(errorMessage(toApiError(caught), t));
    } finally {
      setSending(false);
    }
  };
  return (
    <Dialog open title={t("billing.direct.claimTitle", { number: invoice.invoiceNo })} onClose={onClose}>
      <form method="post" className="flex flex-col gap-3" onSubmit={submit} noValidate data-testid="pay-rapolus-form">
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
            onChange={(e) => setMode(e.target.value as BillingClaimMode)}
            options={modes.map((m) => ({ value: m, label: t(`fees.mode.${m}`) }))}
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
        <TextField
          label={t("billing.direct.note")}
          name="note"
          value={note}
          maxLength={300}
          onChange={(e) => setNote(e.target.value)}
        />
        <div className="flex flex-wrap justify-end gap-2">
          <button type="button" className="btn" onClick={onClose}>
            {t("common.cancel")}
          </button>
          <button type="submit" className="btn btn-primary" disabled={sending}>
            <Check size={16} aria-hidden="true" />
            {sending ? t("common.working") : t("billing.direct.send")}
          </button>
        </div>
      </form>
    </Dialog>
  );
}

/** Payments the school sent to Rapolus, with what Rapolus decided. */
export function ClaimList({
  claims,
  tenantId,
  onDecided,
}: {
  claims: BillingClaim[];
  /** Set for the Super Admin: shows Confirm and Turn down on payments still waiting. */
  tenantId?: string;
  onDecided?: () => void;
}) {
  const { t, lang } = useI18n();
  const locale = localeFor(lang);
  const { toast } = useToast();
  const [busy, setBusy] = useState<string | null>(null);
  const [rejecting, setRejecting] = useState<BillingClaim | null>(null);
  const [error, setError] = useState<string | null>(null);
  if (claims.length === 0) return null;
  const confirm = async (claim: BillingClaim) => {
    if (!tenantId) return;
    setBusy(claim.id);
    setError(null);
    try {
      await platformBillingApi.confirmClaim(tenantId, claim.id);
      toast(t("billing.direct.confirmed", { amount: formatPaise(claim.amountPaise) }));
      onDecided?.();
    } catch (caught) {
      setError(errorMessage(toApiError(caught), t));
    } finally {
      setBusy(null);
    }
  };
  return (
    <div data-testid="billing-claims">
      <FormAlert message={error} />
      <ul className="flex flex-col divide-y divide-line">
        {claims.map((c) => (
          <li key={c.id} className="flex flex-wrap items-center gap-x-3 gap-y-1 py-2.5 text-sm" data-testid="billing-claim">
            <Pill tone={STATUS_TONE[c.status]} dot>
              {t(`billing.direct.status.${c.status}`)}
            </Pill>
            <span className="num font-semibold">{formatPaise(c.amountPaise)}</span>
            <span className="text-ink-2">
              {c.invoiceNo ? `${c.invoiceNo} · ` : ""}
              {t(`fees.mode.${c.mode}`)} · <span className="num">{c.reference}</span> · {formatPlainDate(c.paidOn, locale)}
            </span>
            <span className="w-full text-[12.5px] text-ink-3">
              {t("billing.direct.sentBy", { name: c.claimedByName, when: formatDateTime(c.claimedAt, locale) })}
              {c.note ? ` · ${c.note}` : ""}
              {c.status === "REJECTED" && c.rejectReason ? (
                <span className="block text-bad">{t("billing.direct.rejectedBecause", { reason: c.rejectReason })}</span>
              ) : null}
            </span>
            {tenantId && c.status === "PENDING" ? (
              <span className="flex w-full flex-wrap gap-2">
                <button
                  type="button"
                  className="btn btn-primary btn-sm"
                  disabled={busy !== null}
                  onClick={() => confirm(c)}
                  data-testid="claim-confirm"
                >
                  <Check size={14} aria-hidden="true" />
                  {busy === c.id ? t("common.working") : t("billing.direct.confirm")}
                </button>
                <button
                  type="button"
                  className="btn btn-sm"
                  disabled={busy !== null}
                  onClick={() => setRejecting(c)}
                  data-testid="claim-reject"
                >
                  <X size={14} aria-hidden="true" />
                  {t("billing.direct.reject")}
                </button>
              </span>
            ) : null}
          </li>
        ))}
      </ul>
      {rejecting && tenantId ? (
        <RejectDialog
          claim={rejecting}
          tenantId={tenantId}
          onClose={() => setRejecting(null)}
          onDone={() => {
            setRejecting(null);
            toast(t("billing.direct.rejected"));
            onDecided?.();
          }}
        />
      ) : null}
    </div>
  );
}

function RejectDialog({
  claim,
  tenantId,
  onClose,
  onDone,
}: {
  claim: BillingClaim;
  tenantId: string;
  onClose: () => void;
  onDone: () => void;
}) {
  const { t } = useI18n();
  const [reason, setReason] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [sending, setSending] = useState(false);
  const submit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (reason.trim().length < 3) return setError(t("billing.direct.reasonNeeded"));
    setSending(true);
    setError(null);
    try {
      await platformBillingApi.rejectClaim(tenantId, claim.id, reason.trim());
      onDone();
    } catch (caught) {
      setError(errorMessage(toApiError(caught), t));
    } finally {
      setSending(false);
    }
  };
  return (
    <Dialog open title={t("billing.direct.rejectTitle", { amount: formatPaise(claim.amountPaise) })} onClose={onClose}>
      <form method="post" className="flex flex-col gap-3" onSubmit={submit} noValidate>
        <FormAlert message={error} />
        <TextField
          label={t("billing.direct.reason")}
          hint={t("billing.direct.reasonHint")}
          name="reason"
          value={reason}
          maxLength={300}
          onChange={(e) => setReason(e.target.value)}
        />
        <div className="flex flex-wrap justify-end gap-2">
          <button type="button" className="btn" onClick={onClose}>
            {t("common.cancel")}
          </button>
          <button type="submit" className="btn btn-danger" disabled={sending}>
            {sending ? t("common.working") : t("billing.direct.reject")}
          </button>
        </div>
      </form>
    </Dialog>
  );
}
