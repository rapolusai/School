import { apiFetch, pathSegment } from "./api";
import type {
  BillingDetailsRequest,
  BillingNotice,
  ChangeSubscriptionRequest,
  Invoice,
  InvoiceCheckoutResult,
  InvoiceOrder,
  InvoicePaymentRequest,
  Plan,
  PlanAccess,
  PlanChangeQuote,
  PlanView,
  PlatformHealth,
  RenewalRow,
  SandboxInvoiceCheckout,
  SchoolAccount,
  SchoolBilling,
  StartSubscriptionRequest,
  TenantStatus,
} from "./types";

/* Billing endpoints (docs/api/phase-1-billing.md). Kept apart from api.ts so the slices merge cleanly. */

/** Rapolus's own UPI ID and bank account, for paying an invoice by UPI or bank transfer. */
export type PayTo = {
  upiId: string | null;
  upiName: string | null;
  bankAccountName: string | null;
  bankName: string | null;
  bankAccountNumber: string | null;
  bankIfsc: string | null;
};
export type BillingClaimMode = "UPI" | "BANK_TRANSFER";
export type BillingClaimStatus = "PENDING" | "CONFIRMED" | "REJECTED";
/** A school's "I have paid" for a Rapolus invoice, waiting for (or decided by) the Super Admin. */
export type BillingClaim = {
  id: string;
  invoiceId: string;
  invoiceNo: string | null;
  amountPaise: number;
  mode: BillingClaimMode;
  reference: string;
  paidOn: string;
  note: string | null;
  status: BillingClaimStatus;
  claimedByName: string;
  claimedAt: string;
  decidedByName: string | null;
  decidedAt: string | null;
  rejectReason: string | null;
};
export type BillingClaimRequest = {
  amountPaise: number;
  mode: BillingClaimMode;
  reference: string;
  paidOn: string;
  note?: string;
};
export type DirectBillingPayments = { payTo: PayTo | null; claims: BillingClaim[] };

const id = pathSegment;
const school = (tenantId: string) => `/api/platform/billing/schools/${id(tenantId)}`;

/** The school's own billing (billing.read): plan, trial, invoices and the banner. */
export const billingApi = {
  /** The plan catalogue, without signing in (the sign-up page). */
  publicPlans: () => apiFetch<PlanView[]>("/api/public/plans", { auth: false }),
  mine: () => apiFetch<SchoolBilling>("/api/billing"),
  notice: () => apiFetch<BillingNotice>("/api/billing/notice"),
  /** What changing to the plan would do now, and cost (billing.read + settings.manage). */
  planQuote: (plan: Plan) => apiFetch<PlanChangeQuote>(`/api/billing/plan/quote?plan=${encodeURIComponent(plan)}`),
  /** Upgrade at once (prorated invoice), downgrade at the next renewal, or keep the plan. */
  changePlan: (plan: Plan) => apiFetch<SchoolBilling>("/api/billing/plan", { method: "POST", body: { plan } }),
  withdrawDowngrade: () => apiFetch<SchoolBilling>("/api/billing/plan/pending", { method: "DELETE" }),
  cancelSubscription: (reason: string | null) =>
    apiFetch<SchoolBilling>("/api/billing/cancel", { method: "POST", body: { reason } }),
  resumeSubscription: () => apiFetch<SchoolBilling>("/api/billing/resume", { method: "POST" }),
  /** What the school's plan allows now (any signed-in member of a school). */
  planAccess: () => apiFetch<PlanAccess>("/api/billing/plan-access"),
  invoice: (invoiceId: string) => apiFetch<Invoice>(`/api/billing/invoices/${id(invoiceId)}`),
  payments: () => apiFetch<DirectBillingPayments>("/api/billing/payments"),
  claim: (invoiceId: string, body: BillingClaimRequest) =>
    apiFetch<BillingClaim>(`/api/billing/invoices/${id(invoiceId)}/claims`, { method: "POST", body }),
  updateDetails: (body: BillingDetailsRequest) =>
    apiFetch<SchoolBilling>("/api/billing/details", { method: "PUT", body }),
  /** Starts (or reuses) an online payment of the invoice's whole balance (billing.read + settings.manage). */
  payOnline: (invoiceId: string) =>
    apiFetch<InvoiceOrder>(`/api/billing/invoices/${id(invoiceId)}/orders`, { method: "POST" }),
  order: (orderId: string) => apiFetch<InvoiceOrder>(`/api/billing/orders/${id(orderId)}`),
  verify: (orderId: string, body: { gatewayPaymentId: string; signature: string }) =>
    apiFetch<Invoice>(`/api/billing/orders/${id(orderId)}/verify`, { method: "POST", body }),
  sandboxCheckout: (gatewayOrderId: string) =>
    apiFetch<SandboxInvoiceCheckout>(`/api/billing/sandbox/orders/${id(gatewayOrderId)}`),
  sandboxComplete: (gatewayOrderId: string, outcome: "SUCCESS" | "FAILURE") =>
    apiFetch<InvoiceCheckoutResult>(`/api/billing/sandbox/orders/${id(gatewayOrderId)}/complete`, {
      method: "POST",
      body: { outcome },
    }),
};

/** The Super Admin's console (platform.admin). */
export const platformBillingApi = {
  health: () => apiFetch<PlatformHealth>("/api/platform/health"),
  plans: () => apiFetch<PlanView[]>("/api/platform/billing/plans"),
  renewals: () => apiFetch<RenewalRow[]>("/api/platform/billing/renewals"),
  account: (tenantId: string) => apiFetch<SchoolAccount>(school(tenantId)),
  updateDetails: (tenantId: string, body: BillingDetailsRequest) =>
    apiFetch<SchoolAccount>(`${school(tenantId)}/details`, { method: "PUT", body }),
  start: (tenantId: string, body: StartSubscriptionRequest) =>
    apiFetch<SchoolAccount>(`${school(tenantId)}/subscription`, { method: "POST", body }),
  change: (tenantId: string, body: ChangeSubscriptionRequest) =>
    apiFetch<SchoolAccount>(`${school(tenantId)}/subscription`, { method: "PUT", body }),
  claims: (tenantId: string) => apiFetch<BillingClaim[]>(`${school(tenantId)}/claims`),
  confirmClaim: (tenantId: string, claimId: string) =>
    apiFetch<BillingClaim>(`${school(tenantId)}/claims/${id(claimId)}/confirm`, { method: "POST", body: {} }),
  rejectClaim: (tenantId: string, claimId: string, reason: string) =>
    apiFetch<BillingClaim>(`${school(tenantId)}/claims/${id(claimId)}/reject`, { method: "POST", body: { reason } }),
  issueNext: (tenantId: string) => apiFetch<Invoice>(`${school(tenantId)}/invoices`, { method: "POST" }),
  invoice: (tenantId: string, invoiceId: string) =>
    apiFetch<Invoice>(`${school(tenantId)}/invoices/${id(invoiceId)}`),
  recordPayment: (tenantId: string, invoiceId: string, body: InvoicePaymentRequest) =>
    apiFetch<Invoice>(`${school(tenantId)}/invoices/${id(invoiceId)}/payments`, { method: "POST", body }),
  cancelInvoice: (tenantId: string, invoiceId: string, reason: string) =>
    apiFetch<Invoice>(`${school(tenantId)}/invoices/${id(invoiceId)}/cancel`, {
      method: "POST",
      body: { reason },
    }),
  setStatus: (tenantId: string, status: Extract<TenantStatus, "ACTIVE" | "PAST_DUE">) =>
    apiFetch<SchoolAccount>(`${school(tenantId)}/status`, { method: "POST", body: { status } }),
  suspend: (tenantId: string, reason: string) =>
    apiFetch<SchoolAccount>(`${school(tenantId)}/suspend`, { method: "POST", body: { reason } }),
  reactivate: (tenantId: string) =>
    apiFetch<SchoolAccount>(`${school(tenantId)}/reactivate`, { method: "POST", body: {} }),
  /** Cancels for the school: at the end of its period (or trial), or now (`immediate`: suspended today). */
  cancel: (tenantId: string, reason: string, immediate: boolean) =>
    apiFetch<SchoolAccount>(`${school(tenantId)}/cancel`, { method: "POST", body: { reason, immediate } }),
  /** Takes the school's cancellation back. */
  resume: (tenantId: string) => apiFetch<SchoolAccount>(`${school(tenantId)}/resume`, { method: "POST", body: {} }),
};
