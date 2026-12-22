import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import type { BillingClaim, PayTo } from "@/lib/billing-api";
import { renderInSchool, SCHOOL_ADMIN_BILLING } from "@/test/billing-fixtures";
import { ClaimList, PayRapolus } from "./pay-rapolus";

const { claim, confirmClaim, rejectClaim } = vi.hoisted(() => ({
  claim: vi.fn(),
  confirmClaim: vi.fn(),
  rejectClaim: vi.fn(),
}));
vi.mock("@/lib/billing-api", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@/lib/billing-api")>();
  return {
    ...actual,
    billingApi: { ...actual.billingApi, claim },
    platformBillingApi: { ...actual.platformBillingApi, confirmClaim, rejectClaim },
  };
});

const PAY_TO: PayTo = {
  upiId: "rapolus@okbank",
  upiName: "Rapolus",
  bankAccountName: "Rapolus Account",
  bankName: "Test Bank",
  bankAccountNumber: "000111222333",
  bankIfsc: "TEST0000001",
};
const INVOICE = { id: "inv-1", invoiceNo: "AKS/2026-27/0007", balancePaise: 1_18_000_00 };
const PENDING: BillingClaim = {
  id: "c-1",
  invoiceId: "inv-1",
  invoiceNo: "AKS/2026-27/0007",
  amountPaise: 1_18_000_00,
  mode: "BANK_TRANSFER",
  reference: "UTR12345678",
  paidOn: "2026-12-22",
  note: null,
  status: "PENDING",
  claimedByName: "Asha Admin",
  claimedAt: "2026-12-22T10:00:00Z",
  decidedByName: null,
  decidedAt: null,
  rejectReason: null,
};

describe("paying Rapolus by UPI or bank transfer", () => {
  beforeEach(() => {
    claim.mockReset();
    confirmClaim.mockReset();
    rejectClaim.mockReset();
  });

  it("shows the UPI QR code and bank details, then sends the UTR", async () => {
    const user = userEvent.setup();
    const onSent = vi.fn();
    claim.mockResolvedValue({ ...PENDING });
    renderInSchool(SCHOOL_ADMIN_BILLING, <PayRapolus invoice={INVOICE} payTo={PAY_TO} claims={[]} canClaim onSent={onSent} />);
    const box = screen.getByTestId("pay-rapolus");
    expect(box).toHaveTextContent("Pay ₹1,18,000 to Rapolus");
    expect(within(screen.getByTestId("pay-rapolus-upi")).getByRole("img", { name: /QR code/ })).toBeInTheDocument();
    expect(screen.getByTestId("pay-rapolus-upi-link").getAttribute("href")).toContain("am=118000.00");
    expect(screen.getByTestId("pay-rapolus-bank")).toHaveTextContent("TEST0000001");

    await user.click(screen.getByTestId("pay-rapolus-claim"));
    await user.type(screen.getByLabelText(/Reference|UTR/i), "UTR12345678");
    await user.click(screen.getByRole("button", { name: "Send to Rapolus" }));
    expect(claim).toHaveBeenCalledWith("inv-1", expect.objectContaining({ amountPaise: 1_18_000_00, reference: "UTR12345678" }));
    expect(onSent).toHaveBeenCalled();
  });

  it("says a payment is waiting instead of asking again, and says to contact Rapolus with no details set", () => {
    const { unmount } = renderInSchool(
      SCHOOL_ADMIN_BILLING,
      <PayRapolus invoice={INVOICE} payTo={PAY_TO} claims={[PENDING]} canClaim onSent={() => {}} />,
    );
    expect(screen.getByTestId("pay-rapolus-waiting")).toHaveTextContent("UTR12345678");
    expect(screen.queryByTestId("pay-rapolus-claim")).not.toBeInTheDocument();
    unmount();
    renderInSchool(SCHOOL_ADMIN_BILLING, <PayRapolus invoice={INVOICE} payTo={null} claims={[]} canClaim onSent={() => {}} />);
    expect(screen.getByTestId("pay-rapolus-contact")).toHaveTextContent("contact Rapolus");
  });

  it("lets the Super Admin confirm or turn down a payment, and shows the school why", async () => {
    const user = userEvent.setup();
    const onDecided = vi.fn();
    confirmClaim.mockResolvedValue({ ...PENDING, status: "CONFIRMED" });
    rejectClaim.mockResolvedValue({ ...PENDING, status: "REJECTED" });
    const { unmount } = renderInSchool([], <ClaimList claims={[PENDING]} tenantId="t-1" onDecided={onDecided} />);
    await user.click(screen.getByTestId("claim-confirm"));
    expect(confirmClaim).toHaveBeenCalledWith("t-1", "c-1");
    await user.click(screen.getByTestId("claim-reject"));
    await user.type(screen.getByLabelText(/Reason/), "No such UTR");
    await user.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Turn down" }));
    expect(rejectClaim).toHaveBeenCalledWith("t-1", "c-1", "No such UTR");
    unmount();
    renderInSchool(SCHOOL_ADMIN_BILLING, <ClaimList claims={[{ ...PENDING, status: "REJECTED", rejectReason: "No such UTR" }]} />);
    expect(screen.getByTestId("billing-claim")).toHaveTextContent("Not accepted: No such UTR");
    expect(screen.queryByTestId("claim-confirm")).not.toBeInTheDocument();
  });
});
