import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import type { HomeworkTracker, TrackerRow } from "@/lib/types";
import { renderAs } from "@/test/render";
import { changedMarks, currentMark, markable, markEveryone } from "./class-marking";
import { HomeworkDetailView } from "./homework-detail-view";
import { weekOf } from "./homework-sheet";

const { tracker, mark, options } = vi.hoisted(() => ({ tracker: vi.fn(), mark: vi.fn(), options: vi.fn() }));

vi.mock("@/lib/homework-api", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@/lib/homework-api")>();
  return { ...actual, homeworkApi: { ...actual.homeworkApi, tracker, mark, options } };
});

vi.mock("next/navigation", () => ({
  useRouter: () => ({ push: vi.fn(), replace: vi.fn(), refresh: vi.fn() }),
  usePathname: () => "/app/homework/hw1",
  useSearchParams: () => new URLSearchParams(),
}));

function row(overrides: Partial<TrackerRow> = {}): TrackerRow {
  return {
    studentId: "s1",
    fullName: "Asha Rao",
    admissionNo: "A-1",
    rollNo: 1,
    sectionId: "sec",
    sectionLabel: "Class 5 A",
    status: "MISSING",
    submissionId: null,
    submittedAt: null,
    late: false,
    attempts: 0,
    body: null,
    files: [],
    grade: null,
    remark: null,
    reviewedByName: null,
    reviewedAt: null,
    handedIn: null,
    submittedByName: null,
    extendedTo: null,
    extensionReason: null,
    absentOnDue: false,
    ...overrides,
  };
}

const ROWS = [
  row(),
  row({ studentId: "s2", fullName: "Bala Rao", rollNo: 2, absentOnDue: true }),
  row({ studentId: "s3", fullName: "Chitra Rao", rollNo: 3, status: "SUBMITTED", submissionId: "x", handedIn: "APP" }),
  row({ studentId: "s4", fullName: "Dev Rao", rollNo: 4, status: "NOT_DONE", submissionId: "y", handedIn: "CLASS" }),
];

function trackerOf(rows: TrackerRow[]): HomeworkTracker {
  return {
    homework: {
      id: "hw1",
      title: "Copy table 7",
      instructions: null,
      subjectId: "m",
      subjectName: "Mathematics",
      sections: [{ id: "sec", label: "Class 5 A" }],
      assignedOn: "2026-10-08",
      dueOn: "2026-10-09",
      onlineSubmission: false,
      attachments: [],
      createdByName: "Ravi Kumar",
      createdAt: "2026-10-08T04:00:00Z",
      updatedAt: "2026-10-08T04:00:00Z",
      counts: { students: 4, submitted: 1, late: 0, missing: 2, reviewed: 0, needsRedo: 0, waiting: 1, notDone: 1 },
      canEdit: false,
      canDelete: false,
      today: "2026-10-09",
    },
    counts: { students: 4, submitted: 1, late: 0, missing: 2, reviewed: 0, needsRedo: 0, waiting: 1, notDone: 1 },
    rows,
  };
}

beforeEach(() => {
  tracker.mockResolvedValue(trackerOf(ROWS));
  options.mockResolvedValue({ academicYear: null, today: "2026-10-09", maxAttachments: 5, maxFileBytes: 1, sections: [] });
  mark.mockResolvedValue(trackerOf(ROWS));
});

describe("marking notebooks in class", () => {
  it("marks only students with nothing sent from the app", () => {
    expect(ROWS.map(markable)).toEqual([true, true, false, true]);
    expect(currentMark(ROWS[3])).toBe("NOT_DONE");
    expect(currentMark(ROWS[0])).toBeNull();
  });

  it("'everyone handed in' skips students absent on the due date and keeps chosen marks", () => {
    const draft = markEveryone(ROWS, { s1: "NEEDS_REDO" });
    expect(draft).toEqual({ s1: "NEEDS_REDO" });
    expect(markEveryone(ROWS, {})).toEqual({ s1: "HANDED_IN" });
  });

  it("sends only marks that change something", () => {
    expect(changedMarks(ROWS, { s1: "HANDED_IN", s4: "NOT_DONE", s2: "CLEAR" })).toEqual([
      { studentId: "s1", mark: "HANDED_IN" },
    ]);
    expect(changedMarks(ROWS, { s4: "HANDED_IN" })).toEqual([{ studentId: "s4", mark: "HANDED_IN" }]);
  });

  it("prints Monday to Saturday of the chosen week", () => {
    expect(weekOf("2026-12-24")).toEqual({ from: "2026-12-21", to: "2026-12-26" });
    expect(weekOf("2026-12-21")).toEqual({ from: "2026-12-21", to: "2026-12-26" });
    expect(weekOf("2026-12-27")).toEqual({ from: "2026-12-21", to: "2026-12-26" });
  });

  it("lets a teacher mark the whole class and save once", async () => {
    const user = userEvent.setup();
    renderAs(["dashboard.view", "homework.manage"], <HomeworkDetailView id="hw1" />, ["TEACHER"]);

    expect(await screen.findByText("Absent on due date")).toBeInTheDocument();
    await user.click(screen.getByTestId("mark-in-class"));
    await user.click(screen.getByRole("button", { name: /Everyone handed in/ }));
    const bala = screen.getByRole("radiogroup", { name: "Mark for Bala Rao" });
    await user.click(within(bala).getByRole("radio", { name: "Not done" }));
    await user.click(screen.getByTestId("marks-save"));

    await waitFor(() => expect(mark).toHaveBeenCalled());
    const sent = mark.mock.calls[0][1].marks;
    expect(sent).toContainEqual({ studentId: "s1", mark: "HANDED_IN" });
    expect(sent).toContainEqual({ studentId: "s2", mark: "NOT_DONE" });
    expect(sent.find((m: { studentId: string }) => m.studentId === "s3")).toBeUndefined();
  });
});
