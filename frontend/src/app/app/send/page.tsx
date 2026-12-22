import type { Metadata } from "next";
import { RequirePermission } from "@/components/access";
import { PhoneOutboxView } from "@/components/views/phone-outbox/phone-outbox-view";
import { PERMISSIONS } from "@/lib/permissions";

export const metadata: Metadata = { title: "Send from your phone" };

export default function Page() {
  return (
    <RequirePermission permission={PERMISSIONS.messagesSend}>
      <PhoneOutboxView />
    </RequirePermission>
  );
}
