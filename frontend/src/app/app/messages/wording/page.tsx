import type { Metadata } from "next";
import { RequirePermission } from "@/components/access";
import { WordingView } from "@/components/views/messages/wording-view";
import { PERMISSIONS } from "@/lib/permissions";

export const metadata: Metadata = { title: "Message wording" };

export default function Page() {
  return (
    <RequirePermission permission={PERMISSIONS.settingsManage}>
      <WordingView />
    </RequirePermission>
  );
}
