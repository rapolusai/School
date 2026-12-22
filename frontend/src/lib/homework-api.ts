import { apiFetch, pathSegment } from "./api";
import { sendForm } from "./files-api";
import type {
  FileRef,
  HomeworkDetail,
  HomeworkOptions,
  HomeworkPage,
  HomeworkQuery,
  HomeworkRequest,
  HomeworkSettings,
  HomeworkSheet,
  HomeworkTracker,
  ClassMarkRequest,
  ReviewRequest,
  StudentHomework,
  StudentHomeworkDetail,
  TrackerRow,
} from "./types";

/* Endpoint helpers for docs/api/phase-1-timetable-homework.md (homework). */

const id = pathSegment;

/** "?when=open&page=0…" from the set filters only. Exported for tests. */
export function homeworkQueryString(query: HomeworkQuery): string {
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(query)) {
    if (value === undefined || value === null || value === "") continue;
    params.set(key, String(value));
  }
  const text = params.toString();
  return text ? `?${text}` : "";
}

export type SubmissionInput = { text: string; files: File[]; keepFileIds: string[] };

function submissionForm(input: SubmissionInput): FormData {
  const form = new FormData();
  if (input.text.trim()) form.append("text", input.text);
  for (const file of input.files) form.append("files", file, file.name);
  for (const keep of input.keepFileIds) form.append("keepFileIds", keep);
  return form;
}

export const homeworkApi = {
  options: () => apiFetch<HomeworkOptions>("/api/homework/options"),
  list: (query: HomeworkQuery = {}) => apiFetch<HomeworkPage>(`/api/homework${homeworkQueryString(query)}`),
  get: (homeworkId: string) => apiFetch<HomeworkDetail>(`/api/homework/${id(homeworkId)}`),
  create: (body: HomeworkRequest) => apiFetch<HomeworkDetail>("/api/homework", { method: "POST", body }),
  update: (homeworkId: string, body: HomeworkRequest) =>
    apiFetch<HomeworkDetail>(`/api/homework/${id(homeworkId)}`, { method: "PUT", body }),
  remove: (homeworkId: string) => apiFetch<void>(`/api/homework/${id(homeworkId)}`, { method: "DELETE" }),
  addAttachment: (homeworkId: string, file: File) => {
    const form = new FormData();
    form.append("file", file, file.name);
    return sendForm<FileRef>(`/api/homework/${id(homeworkId)}/attachments`, form);
  },
  removeAttachment: (homeworkId: string, fileId: string) =>
    apiFetch<void>(`/api/homework/${id(homeworkId)}/attachments/${id(fileId)}`, { method: "DELETE" }),
  tracker: (homeworkId: string) => apiFetch<HomeworkTracker>(`/api/homework/${id(homeworkId)}/submissions`),
  review: (homeworkId: string, submissionId: string, body: ReviewRequest) =>
    apiFetch<TrackerRow>(`/api/homework/${id(homeworkId)}/submissions/${id(submissionId)}/review`, {
      method: "PUT",
      body,
    }),
  mark: (homeworkId: string, body: ClassMarkRequest) =>
    apiFetch<HomeworkTracker>(`/api/homework/${id(homeworkId)}/marks`, { method: "POST", body }),
  addPhotos: (homeworkId: string, studentId: string, files: File[]) => {
    const form = new FormData();
    for (const file of files) form.append("files", file, file.name);
    return sendForm<HomeworkTracker>(`/api/homework/${id(homeworkId)}/students/${id(studentId)}/photos`, form);
  },
  extend: (homeworkId: string, studentId: string, body: { dueOn: string; reason?: string | null }) =>
    apiFetch<HomeworkTracker>(`/api/homework/${id(homeworkId)}/students/${id(studentId)}/extension`, {
      method: "PUT",
      body,
    }),
  clearExtension: (homeworkId: string, studentId: string) =>
    apiFetch<HomeworkTracker>(`/api/homework/${id(homeworkId)}/students/${id(studentId)}/extension`, {
      method: "DELETE",
    }),
  sheet: (sectionId: string, from: string, to: string) =>
    apiFetch<HomeworkSheet>(
      `/api/homework/sheet?sectionId=${encodeURIComponent(sectionId)}&from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}`,
    ),
  settings: () => apiFetch<HomeworkSettings>("/api/homework/settings"),
  saveSettings: (body: HomeworkSettings) =>
    apiFetch<HomeworkSettings>("/api/homework/settings", { method: "PUT", body }),

  mine: () => apiFetch<StudentHomework>("/api/me/homework"),
  myDetail: (homeworkId: string) => apiFetch<StudentHomeworkDetail>(`/api/me/homework/${id(homeworkId)}`),
  submit: (homeworkId: string, input: SubmissionInput) =>
    sendForm<StudentHomeworkDetail>(`/api/me/homework/${id(homeworkId)}/submission`, submissionForm(input)),
  /** A parent hands in a child's work (a photo of the notebook, usually). */
  submitForChild: (studentId: string, homeworkId: string, input: SubmissionInput) =>
    sendForm<StudentHomeworkDetail>(
      `/api/me/children/${id(studentId)}/homework/${id(homeworkId)}/submission`,
      submissionForm(input),
    ),
  child: (studentId: string) => apiFetch<StudentHomework>(`/api/me/children/${id(studentId)}/homework`),
  childDetail: (studentId: string, homeworkId: string) =>
    apiFetch<StudentHomeworkDetail>(`/api/me/children/${id(studentId)}/homework/${id(homeworkId)}`),
};
