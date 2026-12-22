"use client";

import { LogOut } from "lucide-react";
import { Brand } from "@/components/brand";
import { useSchoolLogo } from "@/lib/school-logo";
import { translateOr, useI18n, type MessageKey } from "@/lib/i18n";
import type { NavGroup, NavItem } from "@/lib/permissions";
import type { Me } from "@/lib/types";
import { isActivePath, SideNavLink } from "./nav-link";

const GROUP_LABELS: Record<NavGroup, MessageKey> = {
  overview: "nav.group.overview",
  academics: "nav.group.academics",
  finance: "nav.group.finance",
  staff: "nav.group.staff",
  communication: "nav.group.communication",
  administration: "nav.group.administration",
  platform: "nav.group.platform",
};

export function Sidebar({
  me,
  items,
  pathname,
  onSignOut,
}: {
  me: Me;
  items: NavItem[];
  pathname: string;
  onSignOut: () => void;
}) {
  const { t } = useI18n();
  const groups = (Object.keys(GROUP_LABELS) as NavGroup[])
    .map((group) => ({ group, items: items.filter((item) => item.group === group) }))
    .filter((g) => g.items.length > 0);

  const tenant = me.tenant;
  const logo = useSchoolLogo(tenant?.id ?? null);
  const scopeName = tenant ? tenant.name : t("app.fullName");
  const scopeSub = tenant
    ? [translateOr(t, `board.${tenant.board}`, tenant.board), tenant.city].filter(Boolean).join(" · ")
    : t("shell.platformOwner");

  return (
    <aside className="side" data-testid="sidebar">
      {/* Once a school has registered, its own name leads; the platform name shows only for the Super Admin. */}
      <Brand name={tenant ? tenant.name : t("app.name")} logoSrc={logo} />
      <div className="tenant">
        <div className="min-w-0">
          <b>{tenant ? scopeSub : scopeName}</b>
          <span>{tenant ? t("app.fullName") : scopeSub}</span>
        </div>
      </div>
      <nav className="nav" aria-label={t("shell.mainNav")}>
        {groups.map(({ group, items: groupItems }) => (
          <div key={group} className="flex flex-col gap-0.5">
            <p className="nav-group">{t(GROUP_LABELS[group])}</p>
            {groupItems.map((item) => (
              <SideNavLink
                key={item.key}
                item={item}
                label={t(item.labelKey)}
                active={isActivePath(pathname, item.href)}
                lockedLabel={t("billing.limits.lockedLabel", { module: t(item.labelKey) })}
                upgradeLabel={t("billing.limits.upgrade")}
              />
            ))}
          </div>
        ))}
      </nav>
      <div className="side-foot w-full">
        <button type="button" className="nav-link" data-tip={t("shell.signOut")} onClick={onSignOut}>
          <LogOut size={20} strokeWidth={1.8} aria-hidden="true" />
          <span className="lbl">{t("shell.signOut")}</span>
        </button>
      </div>
    </aside>
  );
}
