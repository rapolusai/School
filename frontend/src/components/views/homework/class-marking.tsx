"use client";

import { CalendarClock, Camera } from "lucide-react";
import { useId, useRef, useState } from "react";
import { Dialog } from "@/components/ui/dialog";
import { TextField } from "@/components/ui/field";
import { FormAlert } from "@/components/ui/states";
import { useToast } from "@/components/ui/toast";
import { toApiError } from "@/lib/api";
import { errorMessage } from "@/lib/error-message";
import { fileProblem } from "@/lib/files-api";
import { homeworkApi } from "@/lib/homework-api";
import { useI18n, type MessageKey } from "@/lib/i18n";
import { shrinkImages } from "@/lib/image-shrink";
import type { ClassMark, HomeworkTracker, TrackerRow } from "@/lib/types";

/*
 * Homework for students without a phone: the teacher goes down the class list with the notebooks in hand and marks
 * each one handed in, needs redo or not done, in one save. Work sent from the app (by the student or a parent) is
 * reviewed as before, not marked here.
 */

export const CLASS_MARKS: Exclude<ClassMark, "CLEAR">[] = ["HANDED_IN", "NEEDS_REDO", "NOT_DONE"];

export const CLASS_MARK_LABEL: Record<ClassMark, MessageKey> = {
  HANDED_IN: "homework.mark.HANDED_IN",
  NEEDS_REDO: "homework.mark.NEEDS_REDO",
  NOT_DONE: "homework.mark.NOT_DONE",
  CLEAR: "homework.mark.CLEAR",
};

/** True when the teacher marks this student in class: nothing sent from the app. Pure. */
export function markable(row: TrackerRow): boolean {
  return row.status === "MISSING" || row.handedIn === "CLASS";
}

/** The mark a row stands at now (from an earlier save), or null. Pure. */
export function currentMark(row: TrackerRow): ClassMark | null {
  if (row.handedIn !== "CLASS") return null;
  if (row.status === "NOT_DONE") return "NOT_DONE";
  if (row.status === "NEEDS_REDO") return "NEEDS_REDO";
  return "HANDED_IN";
}

/**
 * "Everyone handed in": every markable student without a mark yet becomes HANDED_IN, except those absent on the due
 * date (they did not bring it). Marks already chosen stay. Pure.
 */
export function markEveryone(rows: TrackerRow[], draft: Record<string, ClassMark>): Record<string, ClassMark> {
  const next = { ...draft };
  for (const row of rows) {
    if (!markable(row) || row.absentOnDue || next[row.studentId] || currentMark(row)) continue;
    next[row.studentId] = "HANDED_IN";
  }
  return next;
}

/** The marks that change something, ready to send. Pure. */
export function changedMarks(rows: TrackerRow[], draft: Record<string, ClassMark>) {
  return rows
    .filter((row) => draft[row.studentId] && draft[row.studentId] !== currentMark(row))
    .filter((row) => !(draft[row.studentId] === "CLEAR" && currentMark(row) === null))
    .map((row) => ({ studentId: row.studentId, mark: draft[row.studentId] }));
}

/** The three-way choice on one row while marking. */
export function MarkChoice({
  row,
  value,
  onChange,
}: {
  row: TrackerRow;
  value: ClassMark | null;
  onChange: (mark: ClassMark) => void;
}) {
  const { t } = useI18n();
  const name = useId();
  const choices: ClassMark[] = currentMark(row) ? [...CLASS_MARKS, "CLEAR"] : CLASS_MARKS;
  return (
    <div className="seg seg-sm" role="radiogroup" aria-label={t("homework.mark.for", { name: row.fullName })}>
      {choices.map((mark) => (
        <label key={mark} data-mark={mark}>
          <input type="radio" name={name} value={mark} checked={value === mark} onChange={() => onChange(mark)} />
          {t(CLASS_MARK_LABEL[mark])}
        </label>
      ))}
    </div>
  );
}

/** The teacher photographs a student's notebook: opens the camera on a phone, a file chooser elsewhere. */
export function NotebookPhotoButton({
  homeworkId,
  row,
  onSaved,
}: {
  homeworkId: string;
  row: TrackerRow;
  onSaved: (tracker: HomeworkTracker) => void;
}) {
  const { t } = useI18n();
  const { toast } = useToast();
  const id = useId();
  const input = useRef<HTMLInputElement>(null);
  const [busy, setBusy] = useState(false);

  const pick = async (picked: FileList | null) => {
    if (!picked || picked.length === 0) return;
    const chosen = Array.from(picked);
    if (input.current) input.current.value = "";
    setBusy(true);
    try {
      const files = await shrinkImages(chosen);
      const bad = files.find((f) => fileProblem(f));
      if (bad) {
        toast(t("files.v.size", { name: bad.name }));
        return;
      }
      const tracker = await homeworkApi.addPhotos(homeworkId, row.studentId, files);
      toast(t("homework.photo.saved", { name: row.fullName }));
      onSaved(tracker);
    } catch (caught) {
      toast(errorMessage(toApiError(caught), t));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <label htmlFor={id} className={`btn btn-sm${busy ? " opacity-60" : ""}`} title={t("homework.photo.add")}>
        <Camera size={16} aria-hidden="true" />
        <span className="sr-only sm:not-sr-only">{busy ? t("common.saving") : t("homework.photo.short")}</span>
      </label>
      <input
        ref={input}
        id={id}
        type="file"
        accept="image/*,.pdf"
        capture="environment"
        multiple
        className="sr-only"
        disabled={busy}
        aria-label={t("homework.photo.for", { name: row.fullName })}
        onChange={(e) => void pick(e.target.files)}
      />
    </>
  );
}

/** A later due date for one student: absent on the day, ill, a family matter. */
export function ExtensionDialog({
  homeworkId,
  dueOn,
  row,
  onClose,
  onSaved,
}: {
  homeworkId: string;
  dueOn: string;
  row: TrackerRow;
  onClose: () => void;
  onSaved: (tracker: HomeworkTracker) => void;
}) {
  const { t } = useI18n();
  const [date, setDate] = useState(row.extendedTo ?? "");
  const [reason, setReason] = useState(row.extensionReason ?? (row.absentOnDue ? t("homework.extend.absent") : ""));
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const save = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (busy) return;
    if (!date || date <= dueOn) {
      setError(t("homework.extend.v.after"));
      return;
    }
    setBusy(true);
    setError(null);
    try {
      onSaved(await homeworkApi.extend(homeworkId, row.studentId, { dueOn: date, reason: reason.trim() || null }));
    } catch (caught) {
      setError(errorMessage(toApiError(caught), t));
    } finally {
      setBusy(false);
    }
  };

  const remove = async () => {
    setBusy(true);
    try {
      onSaved(await homeworkApi.clearExtension(homeworkId, row.studentId));
    } catch (caught) {
      setError(errorMessage(toApiError(caught), t));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Dialog open onClose={onClose} title={t("homework.extend.title", { name: row.fullName })} closeLabel={t("common.close")}>
      <form method="post" className="flex flex-col gap-3.5" onSubmit={save} noValidate>
        <p className="text-[13.5px] text-ink-2">{t("homework.extend.body")}</p>
        <FormAlert message={error} />
        <TextField
          label={t("homework.extend.date")}
          name="dueOn"
          type="date"
          min={dueOn}
          value={date}
          onChange={(e) => setDate(e.target.value)}
        />
        <TextField
          label={t("homework.extend.reason")}
          name="reason"
          maxLength={200}
          value={reason}
          onChange={(e) => setReason(e.target.value)}
        />
        <div className="flex flex-wrap justify-end gap-2">
          {row.extendedTo ? (
            <button type="button" className="btn btn-danger mr-auto" disabled={busy} onClick={() => void remove()}>
              {t("homework.extend.remove")}
            </button>
          ) : null}
          <button type="button" className="btn" onClick={onClose}>
            {t("common.cancel")}
          </button>
          <button type="submit" className="btn btn-primary" disabled={busy} data-testid="extension-save">
            <CalendarClock size={16} aria-hidden="true" />
            {busy ? t("common.saving") : t("homework.extend.save")}
          </button>
        </div>
      </form>
    </Dialog>
  );
}
