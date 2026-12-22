"use client";

import { ArrowLeft, Printer } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { AccessDenied } from "@/components/access";
import { ErrorState, LoadingRows } from "@/components/ui/states";
import { useAuth } from "@/lib/auth";
import { formatPlainDate, todayInIndia } from "@/lib/format";
import { homeworkApi } from "@/lib/homework-api";
import { localeFor, useI18n } from "@/lib/i18n";
import { hasPermission, PERMISSIONS } from "@/lib/permissions";
import { useApiData } from "@/lib/use-api-data";

const PLAIN_DATE = /^\d{4}-\d{2}-\d{2}$/;

/** The Monday of the week holding `date` ("YYYY-MM-DD"), and the Saturday after it. Pure. */
export function weekOf(date: string): { from: string; to: string } {
  const d = new Date(`${date}T00:00:00Z`);
  const back = (d.getUTCDay() + 6) % 7;
  const monday = new Date(d.getTime() - back * 86_400_000);
  const saturday = new Date(monday.getTime() + 5 * 86_400_000);
  return { from: monday.toISOString().slice(0, 10), to: saturday.toISOString().slice(0, 10) };
}

/** A section's homework for one week, laid out for printing: copied into diaries or pinned on the class board. */
export function HomeworkSheetView({ sectionId, week }: { sectionId?: string; week?: string }) {
  const { t, lang } = useI18n();
  const { me } = useAuth();
  const locale = localeFor(lang);
  const options = useApiData("homework:options", homeworkApi.options);
  const [chosen, setChosen] = useState(sectionId ?? "");
  const [day, setDay] = useState(week && PLAIN_DATE.test(week) ? week : todayInIndia());
  const sections = options.data?.sections ?? [];
  const section = sections.find((s) => s.id === chosen) ?? sections[0];
  const range = weekOf(day);
  const sheet = useApiData(section ? `homework:sheet:${section.id}:${range.from}` : null, () =>
    homeworkApi.sheet(section!.id, range.from, range.to),
  );

  if (!hasPermission(me, PERMISSIONS.homeworkManage)) return <AccessDenied />;

  return (
    <>
      <div className="no-print mb-3 flex flex-wrap items-end gap-2">
        <Link href="/app/homework" className="btn">
          <ArrowLeft size={18} aria-hidden="true" />
          {t("homework.back")}
        </Link>
        <label className="field min-w-0">
          <span className="field-label">{t("homework.section")}</span>
          <select className="input" value={section?.id ?? ""} onChange={(e) => setChosen(e.target.value)}>
            {sections.map((s) => (
              <option key={s.id} value={s.id}>
                {s.label}
              </option>
            ))}
          </select>
        </label>
        <label className="field min-w-0">
          <span className="field-label">{t("homework.sheet.week")}</span>
          <input className="input" type="date" value={day} onChange={(e) => e.target.value && setDay(e.target.value)} />
        </label>
        <button type="button" className="btn btn-primary" onClick={() => window.print()} disabled={!sheet.data}>
          <Printer size={18} aria-hidden="true" />
          {t("homework.sheet.print")}
        </button>
      </div>
      <article className="sub-sheet card" data-testid="homework-sheet">
        <header className="mb-3">
          <p className="eyebrow">{sheet.data?.schoolName || me?.tenant?.name}</p>
          <h1 className="mt-1">{t("homework.sheet.title", { section: section?.label ?? "" })}</h1>
          <p className="mt-1 text-ink-2">
            {formatPlainDate(range.from, locale)} – {formatPlainDate(range.to, locale)}
          </p>
        </header>
        {options.error && !options.data ? (
          <ErrorState error={options.error} onRetry={options.reload} />
        ) : !options.data ? (
          <LoadingRows rows={5} />
        ) : !section ? (
          <p className="empty">{t("homework.sheet.noSections")}</p>
        ) : sheet.error && !sheet.data ? (
          <ErrorState error={sheet.error} onRetry={sheet.reload} />
        ) : !sheet.data ? (
          <LoadingRows rows={5} />
        ) : sheet.data.items.length === 0 ? (
          <p className="empty">{t("homework.sheet.empty")}</p>
        ) : (
          <div className="table-wrap">
            <table className="table sub-sheet-table">
              <thead>
                <tr>
                  <th scope="col">{t("homework.dueOn")}</th>
                  <th scope="col">{t("homework.subject")}</th>
                  <th scope="col">{t("homework.sheet.work")}</th>
                  <th scope="col">{t("homework.sheet.handIn")}</th>
                </tr>
              </thead>
              <tbody>
                {sheet.data.items.map((item) => (
                  <tr key={item.id}>
                    <td className="whitespace-nowrap">{formatPlainDate(item.dueOn, locale)}</td>
                    <td>{item.subjectName}</td>
                    <td>
                      <b>{item.title}</b>
                      {item.instructions ? <p className="msg-body text-[13px]">{item.instructions}</p> : null}
                    </td>
                    <td className="text-[13px]">
                      {item.onlineSubmission ? t("homework.sheet.appOrNotebook") : t("homework.sheet.notebook")}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <p className="mt-4 text-[12.5px] text-ink-3">{t("homework.sheet.footer")}</p>
      </article>
    </>
  );
}
