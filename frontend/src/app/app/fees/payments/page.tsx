import type { Metadata } from "next";
import { RequirePermission } from "@/components/access";
import { PaymentClaimsView } from "@/components/views/fees/direct-pay";
import { PERMISSIONS } from "@/lib/permissions";

export const metadata: Metadata = { title: "Payments to check" };

export default function Page() {
  return (
    <RequirePermission permission={PERMISSIONS.feesCollect}>
      <PaymentClaimsView />
    </RequirePermission>
  );
}
