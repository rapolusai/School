"use client";

import {
  ArrowRight,
  BarChart3,
  BookOpen,
  Briefcase,
  Bus,
  CalendarDays,
  Check,
  ClipboardCheck,
  FileCheck2,
  IndianRupee,
  MessageCircle,
  UserPlus,
} from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";

import { BrandMark } from "@/components/brand";
import { LanguageSelect, ThemeToggle } from "@/components/preferences";
import { PlanCards } from "@/components/views/billing/billing-ui";
import { useAuth } from "@/lib/auth";
import { billingApi } from "@/lib/billing-api";
import { useI18n, type MessageKey } from "@/lib/i18n";
import type { PlanView } from "@/lib/types";

const FEATURES: { key: string; icon: typeof UserPlus }[] = [
  { key: "admissions", icon: UserPlus },
  { key: "attendance", icon: ClipboardCheck },
  { key: "fees", icon: IndianRupee },
  { key: "exams", icon: FileCheck2 },
  { key: "timetable", icon: CalendarDays },
  { key: "staff", icon: Briefcase },
  { key: "transport", icon: Bus },
  { key: "library", icon: BookOpen },
  { key: "messages", icon: MessageCircle },
  { key: "reports", icon: BarChart3 },
];

const TRUST = ["trial", "private", "devices", "languages", "backups"] as const;
const PARENT_ITEMS = ["item1", "item2", "item3", "item4"] as const;
const FAQ = ["1", "2", "3", "4"] as const;

/**
 * The public home page at "/": what Akshara does, for whom, and what it costs, with "Start free trial" and "Sign in".
 * Prices come from the same public plan list as sign-up, so the two never disagree.
 * Someone already signed in is sent on to /app, as "/" always did.
 */
export function HomeView() {
  const { t } = useI18n();
  const k = (key: string) => t(key as MessageKey);
  const [plans, setPlans] = useState<PlanView[] | null>(null);
  const auth = useAuth();
  const router = useRouter();

  useEffect(() => {
    if (auth.status === "authenticated") router.replace("/app");
  }, [auth.status, router]);

  useEffect(() => {
    let live = true;
    billingApi
      .publicPlans()
      .then((list) => {
        if (live) setPlans(list);
      })
      .catch(() => {
        if (live) setPlans([]);
      });
    return () => {
      live = false;
    };
  }, []);

  return (
    <div className="home">
      <header className="home-hero">
        <div className="home-wrap">
          <nav className="home-nav" aria-label={t("app.fullName")}>
            <Link href="/" className="home-logo">
              <BrandMark />
              {t("app.name")}
            </Link>
            <div className="home-links">
              <a href="#features">{t("home.nav.features")}</a>
              <a href="#parents">{t("home.nav.parents")}</a>
              <a href="#pricing">{t("home.nav.pricing")}</a>
              <a href="#faq">{t("home.nav.faq")}</a>
            </div>
            <div className="home-nav-actions">
              <LanguageSelect />
              <ThemeToggle />
              <Link href="/login" className="btn home-nav-signin">
                {t("home.signIn")}
              </Link>
              <Link href="/signup" className="btn btn-primary">
                {t("home.startTrial")}
              </Link>
            </div>
          </nav>

          <div className="home-hero-grid">
            <div>
              <span className="home-pill">{t("home.hero.pill")}</span>
              <h1 className="home-title">
                {t("home.hero.title1")} <em>{t("home.hero.title2")}</em>
              </h1>
              <p className="home-lead">{t("home.hero.body")}</p>
              <div className="home-cta">
                <Link href="/signup" className="btn btn-primary home-btn-lg" data-testid="home-start-trial">
                  {t("home.startTrial")} <ArrowRight size={18} aria-hidden="true" />
                </Link>
                <Link href="/login" className="btn home-btn-lg" data-testid="home-sign-in">
                  {t("home.hero.signIn")}
                </Link>
              </div>
              <p className="home-note">{t("home.hero.note")}</p>
            </div>
            <div className="home-shot">
              <div className="home-frame">
                <div className="home-frame-bar" aria-hidden="true">
                  <i />
                  <i />
                  <i />
                </div>
                {/* eslint-disable-next-line @next/next/no-img-element -- a static screenshot; no optimisation needed */}
                <img src="/home/dashboard.jpg" alt={t("home.hero.dashboardAlt")} width={1200} height={750} />
              </div>
              <div className="home-phone">
                {/* eslint-disable-next-line @next/next/no-img-element -- a static screenshot; no optimisation needed */}
                <img src="/home/parent.jpg" alt={t("home.hero.parentAlt")} width={390} height={780} />
              </div>
              <div className="home-badge" aria-hidden="true">
                <span className="home-badge-icon">
                  <Check size={18} />
                </span>
                <span>
                  <b>{t("home.hero.badgeTitle")}</b>
                  {t("home.hero.badgeBody")}
                </span>
              </div>
            </div>
          </div>
        </div>
      </header>

      <div className="home-trust">
        <ul className="home-wrap">
          {TRUST.map((item) => (
            <li key={item}>{k(`home.trust.${item}`)}</li>
          ))}
        </ul>
      </div>

      <main>
        <section id="features" className="home-section">
          <div className="home-wrap">
            <p className="home-eyebrow">{t("home.features.eyebrow")}</p>
            <h2 className="home-h2">{t("home.features.title")}</h2>
            <p className="home-sub">{t("home.features.body")}</p>
            <ul className="home-features">
              {FEATURES.map(({ key, icon: Icon }) => (
                <li key={key} className="home-feature">
                  <span className="home-feature-icon">
                    <Icon size={22} aria-hidden="true" />
                  </span>
                  <h3>{k(`home.f.${key}`)}</h3>
                  <p>{k(`home.f.${key}.body`)}</p>
                </li>
              ))}
            </ul>
          </div>
        </section>

        <section id="parents" className="home-section home-band">
          <div className="home-wrap home-parents">
            <div>
              <p className="home-eyebrow">{t("home.parents.eyebrow")}</p>
              <h2 className="home-h2">{t("home.parents.title")}</h2>
              <ul className="home-ticks">
                {PARENT_ITEMS.map((item) => (
                  <li key={item}>
                    <Check size={16} aria-hidden="true" />
                    {k(`home.parents.${item}`)}
                  </li>
                ))}
              </ul>
              <p className="home-sub">{t("home.parents.roles")}</p>
            </div>
            <div className="home-phone home-phone-lg">
              {/* eslint-disable-next-line @next/next/no-img-element -- a static screenshot; no optimisation needed */}
              <img src="/home/parent.jpg" alt={t("home.hero.parentAlt")} width={390} height={780} />
            </div>
          </div>
        </section>

        <section id="pricing" className="home-section">
          <div className="home-wrap">
            <p className="home-eyebrow">{t("home.pricing.eyebrow")}</p>
            <h2 className="home-h2">{t("home.pricing.title")}</h2>
            <p className="home-sub">{t("home.pricing.body")}</p>
            {plans && plans.length > 0 ? (
              <div className="home-plans" data-testid="home-plans">
                <PlanCards
                  plans={plans}
                  action={() => (
                    <Link href="/signup" className="btn btn-primary mt-auto justify-center">
                      {t("home.startTrial")}
                    </Link>
                  )}
                />
              </div>
            ) : null}
          </div>
        </section>

        <section id="faq" className="home-section home-section-tight">
          <div className="home-wrap">
            <h2 className="home-h2">{t("home.faq.title")}</h2>
            <dl className="home-faq">
              {FAQ.map((n) => (
                <div key={n} className="home-q">
                  <dt>{k(`home.faq.q${n}`)}</dt>
                  <dd>{k(`home.faq.a${n}`)}</dd>
                </div>
              ))}
            </dl>
          </div>
        </section>

        <section className="home-section home-section-tight">
          <div className="home-wrap">
            <div className="home-final">
              <div>
                <h2 className="home-h2">{t("home.cta.title")}</h2>
                <p>{t("home.cta.body")}</p>
              </div>
              <Link href="/signup" className="btn home-btn-lg home-btn-gold">
                {t("home.startTrial")} <ArrowRight size={18} aria-hidden="true" />
              </Link>
            </div>
          </div>
        </section>
      </main>

      <footer className="home-footer">
        <div className="home-wrap">
          <span>{t("home.footer.rights", { year: Math.max(new Date().getFullYear(), 2027) })}</span>
          <span className="home-footer-links">
            <Link href="/login">{t("home.signIn")}</Link>
            <Link href="/signup">{t("home.startTrial")}</Link>
          </span>
        </div>
      </footer>
    </div>
  );
}
