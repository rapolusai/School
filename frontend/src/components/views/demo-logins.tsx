"use client";

import { useEffect, useState } from "react";
import { demoApi, type DemoInfo, type DemoLogin } from "@/lib/demo-api";
import { useI18n, type MessageKey } from "@/lib/i18n";

/** The role behind each demo sign-in's mailbox, for its label. */
const ROLE_KEYS: Record<string, MessageKey> = {
  admin: "role.SCHOOL_ADMIN",
  principal: "role.PRINCIPAL",
  teacher: "role.TEACHER",
  accounts: "role.ACCOUNTANT",
  frontoffice: "role.FRONT_OFFICE",
  parent: "role.PARENT",
  student: "role.STUDENT",
  librarian: "role.LIBRARIAN",
  nurse: "role.NURSE",
  warden: "role.WARDEN",
  stores: "role.STOREKEEPER",
  security: "role.SECURITY",
};

/**
 * "Try the demo school" on the sign-in page: the shared demo school's code, password and one sign-in per role. Tapping
 * a role fills in the form; the person still presses Sign in. Shows nothing while the demo is off.
 */
export function DemoLogins({ onPick }: { onPick: (schoolCode: string, email: string, password: string) => void }) {
  const { t } = useI18n();
  const [info, setInfo] = useState<DemoInfo | null>(null);
  const [picked, setPicked] = useState<string | null>(null);

  useEffect(() => {
    let live = true;
    demoApi
      .info()
      .then((data) => {
        if (live) setInfo(data);
      })
      .catch(() => undefined);
    return () => {
      live = false;
    };
  }, []);

  if (!info?.enabled || !info.schoolCode || !info.password) return null;
  const label = (login: DemoLogin) => (ROLE_KEYS[login.role] ? t(ROLE_KEYS[login.role]) : login.role);
  const pick = (login: DemoLogin) => {
    onPick(info.schoolCode ?? "", login.email, info.password ?? "");
    setPicked(label(login));
  };

  return (
    <section className="demo-logins" aria-labelledby="demo-logins-title" data-testid="demo-logins">
      <h2 id="demo-logins-title">{t("login.demo.title")}</h2>
      <p className="text-sm text-ink-2">{t("login.demo.hint")}</p>
      <dl className="demo-logins-facts">
        <div>
          <dt>{t("login.demo.code")}</dt>
          <dd>{info.schoolCode}</dd>
        </div>
        <div>
          <dt>{t("login.demo.password")}</dt>
          <dd>{info.password}</dd>
        </div>
      </dl>
      <ul className="demo-logins-roles">
        {info.logins.map((login) => (
          <li key={login.email}>
            <button type="button" className="demo-role" title={login.email} onClick={() => pick(login)}>
              {label(login)}
            </button>
          </li>
        ))}
      </ul>
      {picked ? (
        <p className="text-sm text-ink-2" role="status">
          {t("login.demo.filled", { role: picked })}
        </p>
      ) : null}
    </section>
  );
}
