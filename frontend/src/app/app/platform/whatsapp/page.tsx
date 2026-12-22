import type { Metadata } from "next";
import { RequirePermission } from "@/components/access";
import { PlatformWhatsAppView } from "@/components/views/messages/platform-whatsapp-view";
import { PERMISSIONS } from "@/lib/permissions";

export const metadata: Metadata = { title: "WhatsApp" };

export default function Page() {
  return (
    <RequirePermission permission={PERMISSIONS.platformAdmin}>
      <PlatformWhatsAppView />
    </RequirePermission>
  );
}
