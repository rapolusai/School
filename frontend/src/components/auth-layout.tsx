"use client";

import { Check } from "lucide-react";
import Link from "next/link";
import { BrandMark } from "@/components/brand";
import { LanguageSelect, ThemeToggle } from "@/components/preferences";
import { useI18n } from "@/lib/i18n";

/** The prototype's login split: green ruled "register" panel + form column. */
export function AuthLayout({
  title,
  body,
  children,
}: {
  title: string;
  body: string;
  children: React.ReactNode;
}) {
  const { t } = useI18n();
  return (
    <div className="auth">
      <section className="auth-art" aria-label={t("app.fullName")}>
        <div className="ruled" aria-hidden="true" />
        <div className="margin" aria-hidden="true" />
        <div className="auth-glow auth-glow-gold" aria-hidden="true" />
        <div className="auth-glow auth-glow-mint" aria-hidden="true" />
        <Link href="/" className="brand auth-home-link relative" aria-label={t("login.art.home")}>
          <BrandMark />
          {t("app.fullName")}
        </Link>
        <div className="auth-pitch relative hidden flex-col gap-4 min-[861px]:flex">
          <p className="auth-headline">{title}</p>
          <p>{body}</p>
          <ul className="auth-highlights">
            {(["login.art.point.attendance", "login.art.point.fees", "login.art.point.whatsapp", "login.art.point.reports"] as const).map(
              (key) => (
                <li key={key}>
                  <Check size={16} aria-hidden="true" />
                  {t(key)}
                </li>
              ),
            )}
          </ul>
        </div>
        <dl className="auth-stats">
          {(
            [
              ["login.stat.trial.value", "login.stat.trial.label"],
              ["login.stat.languages.value", "login.stat.languages.label"],
              ["login.stat.roles.value", "login.stat.roles.label"],
            ] as const
          ).map(([value, label]) => (
            <div key={value} className="flex flex-col-reverse">
              <dt>
                <span>{t(label)}</span>
              </dt>
              <dd className="m-0">
                <b>{t(value)}</b>
              </dd>
            </div>
          ))}
        </dl>
      </section>
      <main className="auth-form">
        <div className="auth-card">{children}</div>
        <div className="flex flex-wrap items-center justify-center gap-2">
          <LanguageSelect />
          <ThemeToggle withLabel />
        </div>
      </main>
    </div>
  );
}
