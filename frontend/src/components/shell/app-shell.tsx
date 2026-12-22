"use client";

import { usePathname, useRouter } from "next/navigation";
import { useEffect, useRef } from "react";
import { BrandMark } from "@/components/brand";
import { SchoolMark } from "@/components/school-mark";
import { LanguageSelect, ThemeToggle } from "@/components/preferences";
import { BillingBanner, ReadOnlyBanner } from "@/components/views/billing/billing-banner";
import { WhatsAppCreditsChip, WhatsAppLowBanner } from "@/components/views/messages/whatsapp-credits";
import { useAuth } from "@/lib/auth";
import { useFamilyHostelNav } from "@/lib/family-hostel-nav";
import { roleLabel, useI18n } from "@/lib/i18n";
import { navFor } from "@/lib/permissions";
import { applyPlanLocks, usePlanLocks } from "@/lib/plan-access";
import { BottomBar } from "./bottom-bar";
import { Sidebar } from "./sidebar";
import { UserMenu } from "./user-menu";

export function Splash() {
  const { t } = useI18n();
  return (
    <div className="grid min-h-dvh place-items-center" aria-busy="true">
      <div className="flex flex-col items-center gap-3 text-ink-2">
        <BrandMark size={44} />
        <p role="status">{t("common.loading")}</p>
      </div>
    </div>
  );
}

/**
 * Signed-in layout: full sidebar ≥1024px, 76px icon rail 640–1023px, bottom tab bar below
 * 640px. Signed-out visitors are sent to /login (with a safe `next` back to this page).
 */
export function AppShell({ children }: { children: React.ReactNode }) {
  const auth = useAuth();
  const router = useRouter();
  const pathname = usePathname();
  const { t } = useI18n();
  const signingOut = useRef(false);
  const hiddenNav = useFamilyHostelNav(auth.status === "authenticated" ? auth.me : null);
  const planLocks = usePlanLocks(auth.status === "authenticated" ? auth.me : null);

  useEffect(() => {
    if (auth.status !== "anonymous") return;
    if (signingOut.current) {
      router.replace("/login");
    } else {
      router.replace(`/login?next=${encodeURIComponent(pathname)}`);
    }
  }, [auth.status, pathname, router]);

  // Inside a school, the browser tab carries the school's name ("Dashboard · Sunrise Public School").
  const schoolName = auth.status === "authenticated" ? (auth.me.tenant?.name ?? null) : null;
  useEffect(() => {
    if (!schoolName) return;
    const rename = () => {
      const title = document.title;
      if (title.endsWith(" · Rapolus")) document.title = `${title.slice(0, -" · Rapolus".length)} · ${schoolName}`;
      else if (title === "Rapolus School Cloud") document.title = schoolName;
    };
    rename();
    const head = document.querySelector("head");
    if (!head) return;
    const observer = new MutationObserver(rename);
    observer.observe(head, { subtree: true, childList: true, characterData: true });
    return () => observer.disconnect();
  }, [schoolName, pathname]);

  if (auth.status !== "authenticated") return <Splash />;

  const me = auth.me;
  const items = applyPlanLocks(
    navFor(me).filter((item) => !hiddenNav.has(item.key)),
    planLocks,
    me,
  );
  const signOut = () => {
    signingOut.current = true;
    void auth.logout();
  };
  const primaryRole = me.platformAdmin
    ? t("shell.superAdmin")
    : me.roles.length
      ? roleLabel(t, me.roles[0])
      : "";

  return (
    <div className="shell">
      <a href="#main" className="skip-link">
        {t("common.skipToContent")}
      </a>
      <Sidebar me={me} items={items} pathname={pathname} onSignOut={signOut} />
      <div className="main">
        <header className="top">
          <span className="mobile-only">
            <SchoolMark logoFileId={me.tenant?.logoFileId} size={30} />
          </span>
          <p className="top-title" data-testid="tenant-name">
            {me.tenant ? me.tenant.name : t("app.fullName")}
          </p>
          <WhatsAppCreditsChip />
          <LanguageSelect />
          <ThemeToggle />
          <UserMenu me={me} roleLabel={primaryRole} onSignOut={signOut} />
        </header>
        <main id="main" className="content" tabIndex={-1}>
          <ReadOnlyBanner />
          <BillingBanner pathname={pathname} />
          <WhatsAppLowBanner pathname={pathname} />
          {children}
        </main>
      </div>
      <BottomBar items={items} pathname={pathname} onSignOut={signOut} />
    </div>
  );
}
