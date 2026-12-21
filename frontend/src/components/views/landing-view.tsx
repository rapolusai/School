"use client";

import {
  ArrowRight,
  BadgeCheck,
  Briefcase,
  Bus,
  CalendarCheck,
  CalendarClock,
  ChartColumn,
  Check,
  ClipboardList,
  FileSpreadsheet,
  IndianRupee,
  Languages,
  Library,
  MessageCircle,
  ShieldCheck,
  Smartphone,
  UserPlus,
  type LucideIcon,
} from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useId, useRef, useState } from "react";
import { BrandMark } from "@/components/brand";
import { LanguageSelect, ThemeToggle } from "@/components/preferences";
import { Pill } from "@/components/ui/pill";
import { planLabel } from "@/components/views/billing/billing-ui";
import { useAuth } from "@/lib/auth";
import { billingApi } from "@/lib/billing-api";
import { formatPaise } from "@/lib/format";
import { plural, translateOr, useI18n, type MessageKey, type Translate } from "@/lib/i18n";
import { PLANS, type PlanView } from "@/lib/types";

const FEATURES: readonly [LucideIcon, MessageKey, MessageKey][] = [
  [UserPlus, "home.feature.admissions", "home.feature.admissionsBody"],
  [CalendarCheck, "home.feature.attendance", "home.feature.attendanceBody"],
  [IndianRupee, "home.feature.fees", "home.feature.feesBody"],
  [ClipboardList, "home.feature.exams", "home.feature.examsBody"],
  [CalendarClock, "home.feature.timetable", "home.feature.timetableBody"],
  [Briefcase, "home.feature.staff", "home.feature.staffBody"],
  [Bus, "home.feature.transport", "home.feature.transportBody"],
  [Library, "home.feature.library", "home.feature.libraryBody"],
  [MessageCircle, "home.feature.whatsapp", "home.feature.whatsappBody"],
  [ChartColumn, "home.feature.reports", "home.feature.reportsBody"],
];

const ROLES: readonly { key: string; label: MessageKey; points: readonly MessageKey[] }[] = [
  { key: "principal", label: "home.role.principal", points: ["home.role.principal.1", "home.role.principal.2", "home.role.principal.3"] },
  { key: "teacher", label: "home.role.teacher", points: ["home.role.teacher.1", "home.role.teacher.2", "home.role.teacher.3"] },
  { key: "accountant", label: "home.role.accountant", points: ["home.role.accountant.1", "home.role.accountant.2", "home.role.accountant.3"] },
  { key: "parent", label: "home.role.parent", points: ["home.role.parent.1", "home.role.parent.2", "home.role.parent.3"] },
  { key: "student", label: "home.role.student", points: ["home.role.student.1", "home.role.student.2", "home.role.student.3"] },
];

const TRUST: readonly [LucideIcon, MessageKey][] = [
  [BadgeCheck, "home.trust.trial"],
  [Languages, "home.trust.languages"],
  [Smartphone, "home.trust.devices"],
  [ShieldCheck, "home.trust.separate"],
  [FileSpreadsheet, "home.trust.import"],
];

const FAQ: readonly [MessageKey, MessageKey][] = [
  ["home.faq.safe", "home.faq.safeBody"],
  ["home.faq.trial", "home.faq.trialBody"],
  ["home.faq.import", "home.faq.importBody"],
  ["home.faq.parents", "home.faq.parentsBody"],
  ["home.faq.plan", "home.faq.planBody"],
  ["home.faq.languages", "home.faq.languagesBody"],
];

/**
 * The public home page at "/": what Akshara does, for whom, and what it costs, with the way in to the free trial and
 * to sign-in. Someone already signed in goes straight on to the app, as "/" always did.
 */
export function LandingView() {
  const { t } = useI18n();
  const auth = useAuth();
  const router = useRouter();

  useEffect(() => {
    if (auth.status === "authenticated") router.replace("/app");
  }, [auth.status, router]);

  return (
    <div className="home" data-testid="home">
      <a href="#home-main" className="skip-link">
        {t("home.skip")}
      </a>
      <header className="home-nav">
        <Link href="/" className="brand home-brand" aria-label={t("app.fullName")}>
          <BrandMark />
          <span className="brand-name">{t("app.name")}</span>
        </Link>
        <nav aria-label={t("home.nav.label")} className="home-nav-links">
          <a href="#features">{t("home.nav.features")}</a>
          <a href="#roles">{t("home.nav.roles")}</a>
          <a href="#pricing">{t("home.nav.pricing")}</a>
          <a href="#faq">{t("home.nav.faq")}</a>
        </nav>
        <div className="home-nav-actions">
          <LanguageSelect />
          <ThemeToggle />
          <Link href="/login" className="btn btn-ghost btn-sm">
            {t("home.signIn")}
          </Link>
          <Link href="/signup" className="btn btn-primary btn-sm home-nav-trial">
            {t("home.startTrial")}
          </Link>
        </div>
      </header>

      <main id="home-main">
        <section className="home-hero" aria-labelledby="home-title">
          <div className="ruled" aria-hidden="true" />
          <div className="margin" aria-hidden="true" />
          <div className="home-hero-inner">
            <div className="home-hero-copy">
              <p className="home-eyebrow">{t("home.hero.eyebrow")}</p>
              <h1 id="home-title" className="home-headline">
                {t("home.hero.title")}
              </h1>
              <p className="home-lede">{t("home.hero.body")}</p>
              <div className="home-ctas">
                <Link href="/signup" className="btn btn-lg home-cta-primary" data-testid="home-start-trial">
                  {t("home.startTrial")}
                  <ArrowRight size={18} aria-hidden="true" />
                </Link>
                <Link href="/login" className="btn btn-lg home-cta-secondary">
                  {t("home.signInSchool")}
                </Link>
              </div>
              <p className="home-hero-note">{t("home.hero.note")}</p>
            </div>
            <HeroPreview t={t} />
          </div>
        </section>

        <section className="home-trust" aria-label={t("home.trust.label")}>
          <ul>
            {TRUST.map(([Icon, key]) => (
              <li key={key}>
                <Icon size={18} aria-hidden="true" />
                {t(key)}
              </li>
            ))}
          </ul>
        </section>

        <section id="features" className="home-section" aria-labelledby="features-title">
          <div className="home-section-head">
            <p className="home-kicker">{t("home.features.kicker")}</p>
            <h2 id="features-title">{t("home.features.title")}</h2>
            <p>{t("home.features.body")}</p>
          </div>
          <ul className="home-features">
            {FEATURES.map(([Icon, title, body]) => (
              <li key={title} className="home-feature reveal">
                <span className="home-feature-icon" aria-hidden="true">
                  <Icon size={20} />
                </span>
                <h3>{t(title)}</h3>
                <p>{t(body)}</p>
              </li>
            ))}
          </ul>
        </section>

        <section id="roles" className="home-section home-section-tint" aria-labelledby="roles-title">
          <div className="home-section-head">
            <p className="home-kicker">{t("home.roles.kicker")}</p>
            <h2 id="roles-title">{t("home.roles.title")}</h2>
            <p>{t("home.roles.body")}</p>
          </div>
          <RoleTabs t={t} />
        </section>

        <section id="pricing" className="home-section" aria-labelledby="pricing-title">
          <div className="home-section-head">
            <p className="home-kicker">{t("home.pricing.kicker")}</p>
            <h2 id="pricing-title">{t("home.pricing.title")}</h2>
            <p>{t("home.pricing.body")}</p>
          </div>
          <Pricing t={t} />
        </section>

        <section id="faq" className="home-section home-section-tint" aria-labelledby="faq-title">
          <div className="home-section-head">
            <p className="home-kicker">{t("home.faq.kicker")}</p>
            <h2 id="faq-title">{t("home.faq.title")}</h2>
          </div>
          <div className="home-faq">
            {FAQ.map(([q, a]) => (
              <details key={q}>
                <summary>{t(q)}</summary>
                <p>{t(a)}</p>
              </details>
            ))}
          </div>
        </section>

        <section className="home-final" aria-labelledby="final-title">
          <div className="ruled" aria-hidden="true" />
          <h2 id="final-title">{t("home.final.title")}</h2>
          <p>{t("home.final.body")}</p>
          <div className="home-ctas">
            <Link href="/signup" className="btn btn-lg home-cta-primary">
              {t("home.startTrial")}
              <ArrowRight size={18} aria-hidden="true" />
            </Link>
            <Link href="/login" className="btn btn-lg home-cta-secondary">
              {t("home.signIn")}
            </Link>
          </div>
        </section>
      </main>

      <footer className="home-footer">
        <span className="brand">
          <BrandMark size={26} />
          {t("app.fullName")}
        </span>
        <nav aria-label={t("home.footer.label")}>
          <Link href="/signup">{t("home.startTrial")}</Link>
          <Link href="/login">{t("home.signIn")}</Link>
          <a href="#pricing">{t("home.nav.pricing")}</a>
          <a href="#faq">{t("home.nav.faq")}</a>
        </nav>
        <p>{t("home.footer.made")}</p>
      </footer>
    </div>
  );
}

/** A drawn sample of the dashboard: an attendance register, the day's fee collection and a sent notice. */
function HeroPreview({ t }: { t: Translate }) {
  const days = ["P", "P", "P", "A", "P", "P", "L", "P", "P", "P", "P", "P", "A", "P"];
  const bars = [38, 52, 30, 64, 48, 72, 58, 80, 66, 90];
  return (
    <figure className="home-preview" aria-label={t("home.preview.label")}>
      <div className="home-preview-card home-preview-register">
        <div className="home-preview-head">
          <span>{t("home.preview.register")}</span>
          <span className="home-preview-chip">{t("home.preview.present")}</span>
        </div>
        <div className="home-preview-ticks" aria-hidden="true">
          {days.map((d, i) => (
            <span key={i} className={`tick tick-${d}`}>
              {d === "P" ? "✓" : d}
            </span>
          ))}
        </div>
        <div className="home-preview-meter" aria-hidden="true">
          <span style={{ width: "94%" }} />
        </div>
      </div>
      <div className="home-preview-card home-preview-fees">
        <div className="home-preview-head">
          <span>{t("home.preview.fees")}</span>
          <b>₹1,84,300</b>
        </div>
        <div className="home-preview-bars" aria-hidden="true">
          {bars.map((h, i) => (
            <span key={i} style={{ height: `${h}%` }} />
          ))}
        </div>
      </div>
      <div className="home-preview-card home-preview-notice">
        <MessageCircle size={18} aria-hidden="true" />
        <span>
          <b>{t("home.preview.notice")}</b>
          <small>{t("home.preview.noticeSent")}</small>
        </span>
      </div>
      <figcaption className="sr-only">{t("home.preview.caption")}</figcaption>
    </figure>
  );
}

/** One tab per role; arrow keys move between them, as a tablist should. */
function RoleTabs({ t }: { t: Translate }) {
  const [active, setActive] = useState(0);
  const base = useId();
  const tabs = useRef<(HTMLButtonElement | null)[]>([]);
  const onKey = (event: React.KeyboardEvent) => {
    const step = event.key === "ArrowRight" ? 1 : event.key === "ArrowLeft" ? -1 : 0;
    if (!step) return;
    event.preventDefault();
    const next = (active + step + ROLES.length) % ROLES.length;
    setActive(next);
    tabs.current[next]?.focus();
  };
  const role = ROLES[active];
  return (
    <div className="home-roles">
      <div role="tablist" aria-label={t("home.roles.title")} className="home-roles-tabs" onKeyDown={onKey}>
        {ROLES.map((r, i) => (
          <button
            key={r.key}
            ref={(el) => {
              tabs.current[i] = el;
            }}
            type="button"
            role="tab"
            id={`${base}-tab-${r.key}`}
            aria-selected={i === active}
            aria-controls={`${base}-panel`}
            tabIndex={i === active ? 0 : -1}
            onClick={() => setActive(i)}
          >
            {t(r.label)}
          </button>
        ))}
      </div>
      <div role="tabpanel" id={`${base}-panel`} aria-labelledby={`${base}-tab-${role.key}`} className="home-roles-panel" data-testid="home-role-panel">
        <ul>
          {role.points.map((p) => (
            <li key={p}>
              <Check size={18} aria-hidden="true" />
              {t(p)}
            </li>
          ))}
        </ul>
      </div>
    </div>
  );
}

/** The plans and prices from the same public list sign-up uses, so the two never disagree. */
function Pricing({ t }: { t: Translate }) {
  const [plans, setPlans] = useState<PlanView[] | null>(null);
  useEffect(() => {
    let live = true;
    billingApi
      .publicPlans()
      .then((list) => {
        if (live) setPlans(list);
      })
      .catch(() => undefined);
    return () => {
      live = false;
    };
  }, []);
  const options = plans ?? PLANS.map((plan) => ({ plan }) as Partial<PlanView> & { plan: PlanView["plan"] });
  return (
    <>
      <ul className="home-plans" data-testid="home-plans">
        {options.map((p) => (
          <li key={p.plan} className={`home-plan${p.popular ? " is-popular" : ""}`}>
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h3>{planLabel(t, p.plan)}</h3>
              {p.popular ? <Pill tone="info">{t("billing.plans.popular")}</Pill> : null}
            </div>
            {p.pricePerStudentPerYearPaise !== undefined ? (
              <p className="home-plan-price">
                <b>{formatPaise(p.pricePerStudentPerYearPaise)}</b> <span>{t("billing.plans.perStudentYear")}</span>
              </p>
            ) : null}
            {p.features ? (
              <>
                <p className="home-plan-limits">
                  {p.maxStudents === null
                    ? t("billing.plans.unlimitedStudents")
                    : t("billing.plans.upToStudents", { count: (p.maxStudents ?? 0).toLocaleString("en-IN") })}
                  {" · "}
                  {p.maxBranches === null || p.maxBranches === undefined
                    ? t("billing.plans.unlimitedBranches")
                    : plural(t, "billing.plans.branches", p.maxBranches)}
                </p>
                <ul className="home-plan-features">
                  {p.features.map((f) => (
                    <li key={f}>
                      <Check size={16} aria-hidden="true" />
                      {translateOr(t, `billing.feature.${f}`, f)}
                    </li>
                  ))}
                </ul>
              </>
            ) : null}
            <Link href="/signup" className={`btn ${p.popular ? "btn-primary" : "btn-ghost"} mt-auto`}>
              {t("home.pricing.cta")}
            </Link>
          </li>
        ))}
      </ul>
      <p className="home-pricing-note">{t("home.pricing.note")}</p>
    </>
  );
}
