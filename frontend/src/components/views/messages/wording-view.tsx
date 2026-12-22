"use client";

import { PenLine, RotateCcw } from "lucide-react";
import { useState } from "react";
import { TextAreaField } from "@/components/ui/field";
import { ErrorState, FormAlert, LoadingRows, PageHead } from "@/components/ui/states";
import { useToast } from "@/components/ui/toast";
import { toApiError } from "@/lib/api";
import { templatesApi, type MessageTemplate } from "@/lib/direct-pay-api";
import { errorMessage } from "@/lib/error-message";
import { formatDateTime } from "@/lib/format";
import { localeFor, useI18n } from "@/lib/i18n";
import { useApiData } from "@/lib/use-api-data";

/** What each message is, in plain words (the wording itself is English only). */
const NAMES: Record<string, string> = {
  "admissions.enquiry_ack": "Admission enquiry received",
  "attendance.absence": "Absence alert",
  "calendar.reminder": "Event reminder",
  "chat.to_parent": "New chat message to a parent",
  "chat.to_staff": "New chat message to a teacher",
  "communication.circular": "Circular",
  "exams.results_published": "Exam results published",
  "fees.receipt": "Fee receipt",
  "fees.reminder": "Fee reminder",
  "frontoffice.gate_pass_otp": "Early pickup approved (with code)",
  "health.hospital": "Taken to hospital",
  "health.sent_home": "Sent home from the infirmary",
  "homework.assigned": "New homework",
  "homework.due": "Homework not submitted",
  "homework.not_done": "Homework marked not done",
  "hostel.pass_decided": "Hostel leave decided",
  "hostel.roll_call_absent": "Missed hostel roll call",
  "lessons.online_test": "New online test (to parent)",
  "lessons.online_test_student": "New online test (to student)",
  "library.hold_ready": "Reserved library book ready",
  "library.overdue": "Library book overdue",
  "ptm.reminder": "Parent-teacher meeting reminder",
  "ptm.reminder_video": "Parent-teacher video meeting reminder",
  "transport.approaching": "Bus approaching",
  "transport.boarded": "Child boarded the bus",
  "transport.delayed": "Bus running late",
  "transport.dropped": "Child dropped by the bus",
};

export function templateName(key: string): string {
  return NAMES[key] ?? key;
}

/** The placeholders a text is missing, from the ones it must keep. */
export function missingPlaceholders(text: string, placeholders: string[]): string[] {
  return placeholders.filter((p) => !text.includes(`{${p}}`));
}

/** /app/messages/wording: the school rewords its messages for email and its own WhatsApp. */
export function WordingView() {
  const { t } = useI18n();
  const list = useApiData("message-templates", templatesApi.list);
  return (
    <div className="flex flex-col gap-4">
      <PageHead eyebrow={t("wording.eyebrow")} title={t("wording.title")} />
      <p className="max-w-3xl text-sm text-ink-2">{t("wording.sub")}</p>
      {list.error && !list.data ? (
        <ErrorState error={list.error} onRetry={list.reload} />
      ) : !list.data ? (
        <LoadingRows rows={5} />
      ) : (
        <div className="grid gap-3 lg:grid-cols-2">
          {list.data.map((tpl) => (
            <TemplateCard key={tpl.key} template={tpl} onChanged={list.reload} />
          ))}
        </div>
      )}
    </div>
  );
}

function TemplateCard({ template, onChanged }: { template: MessageTemplate; onChanged: () => void }) {
  const { t, lang } = useI18n();
  const { toast } = useToast();
  const [draft, setDraft] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const current = template.text ?? template.defaultText;

  const save = async () => {
    if (draft === null) return;
    const missing = missingPlaceholders(draft, template.placeholders);
    if (missing.length > 0) return setError(t("wording.missing", { words: missing.map((m) => `{${m}}`).join(", ") }));
    setBusy(true);
    setError(null);
    try {
      await templatesApi.save(template.key, draft);
      toast(t("wording.saved"));
      setDraft(null);
      onChanged();
    } catch (caught) {
      setError(errorMessage(toApiError(caught), t));
    } finally {
      setBusy(false);
    }
  };
  const reset = async () => {
    setBusy(true);
    setError(null);
    try {
      await templatesApi.reset(template.key);
      toast(t("wording.resetDone"));
      setDraft(null);
      onChanged();
    } catch (caught) {
      setError(errorMessage(toApiError(caught), t));
    } finally {
      setBusy(false);
    }
  };

  return (
    <section className="card flex flex-col gap-2" data-testid={`wording-${template.key}`}>
      <div className="flex items-start justify-between gap-2">
        <div>
          <h2 className="text-[15px] font-semibold">{templateName(template.key)}</h2>
          <p className="text-[12px] text-ink-3">
            {template.text
              ? t("wording.changedBy", {
                  name: template.updatedBy ?? "",
                  date: template.updatedAt ? formatDateTime(template.updatedAt, localeFor(lang)) : "",
                })
              : t("wording.standard")}
          </p>
        </div>
        {draft === null ? (
          <button type="button" className="btn btn-sm" onClick={() => setDraft(current)}>
            <PenLine size={15} aria-hidden="true" />
            {t("wording.edit")}
          </button>
        ) : null}
      </div>
      <FormAlert message={error} />
      {draft === null ? (
        <p className="whitespace-pre-line text-[13.5px]">{current}</p>
      ) : (
        <>
          <TextAreaField
            label={t("wording.field")}
            name={`wording-${template.key}`}
            rows={4}
            maxLength={1000}
            value={draft}
            onChange={(e) => setDraft(e.target.value)}
          />
          <p className="text-[12px] text-ink-3">
            {t("wording.keep")} {template.placeholders.map((p) => `{${p}}`).join(" ")}
          </p>
          <div className="flex flex-wrap gap-2">
            <button type="button" className="btn btn-primary btn-sm" disabled={busy} onClick={save}>
              {busy ? t("common.working") : t("wording.save")}
            </button>
            <button type="button" className="btn btn-sm" disabled={busy} onClick={() => setDraft(null)}>
              {t("wording.cancel")}
            </button>
          </div>
        </>
      )}
      {template.text && draft === null ? (
        <div className="flex flex-col gap-1 border-t border-line pt-2">
          <p className="text-[12px] text-ink-3">
            {t("wording.standard")}: {template.defaultText}
          </p>
          <button type="button" className="btn btn-sm self-start" disabled={busy} onClick={reset}>
            <RotateCcw size={15} aria-hidden="true" />
            {t("wording.reset")}
          </button>
        </div>
      ) : null}
    </section>
  );
}
