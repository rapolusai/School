import { apiFetch, pathSegment } from "./api";
import type { Receipt } from "./types";

/* Fees paid straight to the school's own UPI or bank account, and the school's WhatsApp choice. */

const id = pathSegment;

export type SchoolPaymentSettings = {
  upiId: string | null;
  upiName: string | null;
  bankAccountName: string | null;
  bankName: string | null;
  bankAccountNumber: string | null;
  bankIfsc: string | null;
  note: string | null;
  onlineGateway?: boolean;
};

export type PayOptions = SchoolPaymentSettings & { online: boolean };

export type DirectMode = "UPI" | "BANK_TRANSFER";
export type ClaimStatus = "PENDING" | "CONFIRMED" | "REJECTED";

export type PaymentClaim = {
  id: string;
  studentId: string;
  studentName: string;
  classLabel: string | null;
  admissionNo: string | null;
  amountPaise: number;
  mode: DirectMode;
  reference: string;
  paidOn: string;
  note: string | null;
  status: ClaimStatus;
  claimedByName: string | null;
  claimedAt: string;
  decidedByName: string | null;
  decidedAt: string | null;
  rejectReason: string | null;
  receiptId: string | null;
  receiptNo: string | null;
};

export type ClaimRequest = { amountPaise: number; mode: DirectMode; reference: string; paidOn: string; note?: string };

export type WhatsAppMode = "OFF" | "OWN" | "RAPOLUS";
export type WhatsAppSettings = {
  mode: WhatsAppMode;
  credits: number;
  packMessages: number;
  packPricePaise: number;
  waitingInOutbox: number;
  /** Below this many messages left, admins are warned to buy a pack. */
  lowBalance: number;
  /** When an admin last asked Rapolus for a pack (cleared once a pack is added). */
  packRequestedAt: string | null;
};

/** Below this many messages left a school counts as low (the API sends its own value as lowBalance too). */
export const WHATSAPP_LOW_BALANCE = 50;

/** A school's WhatsApp choice and balance, as the Super Admin's schools list shows it. */
export type WhatsAppBalance = { tenantId: string; mode: WhatsAppMode; credits: number; packRequestedAt: string | null };
export type OutboxItem = {
  id: string;
  createdAt: string;
  recipientName: string | null;
  phone: string;
  text: string;
  about: string | null;
};

const child = (studentId: string) => `/api/me/children/${id(studentId)}/fees`;

export const directPayApi = {
  settings: () => apiFetch<SchoolPaymentSettings>("/api/fees/payment-settings"),
  saveSettings: (body: SchoolPaymentSettings) =>
    apiFetch<SchoolPaymentSettings>("/api/fees/payment-settings", { method: "PUT", body }),
  claims: (pending: boolean) => apiFetch<PaymentClaim[]>(`/api/fees/claims?pending=${pending}`),
  pendingCount: () => apiFetch<{ pending: number }>("/api/fees/claims/count"),
  confirm: (claimId: string) => apiFetch<Receipt>(`/api/fees/claims/${id(claimId)}/confirm`, { method: "POST" }),
  reject: (claimId: string, reason: string) =>
    apiFetch<PaymentClaim>(`/api/fees/claims/${id(claimId)}/reject`, { method: "POST", body: { reason } }),

  payOptions: (studentId: string) => apiFetch<PayOptions>(`${child(studentId)}/pay-options`),
  childClaims: (studentId: string) => apiFetch<PaymentClaim[]>(`${child(studentId)}/claims`),
  claim: (studentId: string, body: ClaimRequest) =>
    apiFetch<PaymentClaim>(`${child(studentId)}/claims`, { method: "POST", body }),
};

export const whatsAppApi = {
  settings: () => apiFetch<WhatsAppSettings>("/api/whatsapp"),
  change: (mode: WhatsAppMode) => apiFetch<WhatsAppSettings>("/api/whatsapp", { method: "PUT", body: { mode } }),
  outbox: () => apiFetch<OutboxItem[]>("/api/whatsapp/outbox"),
  requestPack: () => apiFetch<WhatsAppSettings>("/api/whatsapp/pack-request", { method: "POST" }),
  balances: () => apiFetch<WhatsAppBalance[]>("/api/platform/whatsapp/balances"),
  sent: (messageId: string) => apiFetch<void>(`/api/whatsapp/outbox/${id(messageId)}/sent`, { method: "POST" }),
  platform: (tenantId: string) => apiFetch<WhatsAppSettings>(`/api/platform/schools/${id(tenantId)}/whatsapp`),
  addCredits: (tenantId: string, messages: number) =>
    apiFetch<WhatsAppSettings>(`/api/platform/schools/${id(tenantId)}/whatsapp/credits`, {
      method: "POST",
      body: { messages },
    }),
};

/** upi://pay link a phone opens in GPay, PhonePe, Paytm or BHIM with the school's UPI ID and the amount filled in. */
export function upiLink(upiId: string, name: string | null, amountPaise: number, note: string): string {
  const params = new URLSearchParams({ pa: upiId, cu: "INR", am: (amountPaise / 100).toFixed(2), tn: note.slice(0, 50) });
  if (name) params.set("pn", name);
  return `upi://pay?${params.toString().replace(/\+/g, "%20")}`;
}

/** wa.me link that opens WhatsApp with the message ready to send to an Indian mobile number. */
export function waLink(phone: string, text: string): string {
  let digits = phone.replace(/\D/g, "");
  if (digits.length === 10) digits = `91${digits}`;
  return `https://wa.me/${digits}?text=${encodeURIComponent(text)}`;
}
