import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import type { OutboxPage, OutboxRow } from "@/lib/types";
import { renderAs } from "@/test/render";
import { PhoneOutboxView } from "./phone-outbox-view";

const { listOutbox, markOutboxSent, skipOutbox, skipAllOutbox } = vi.hoisted(() => ({
  listOutbox: vi.fn(),
  markOutboxSent: vi.fn(),
  skipOutbox: vi.fn(),
  skipAllOutbox: vi.fn(),
}));

vi.mock("@/lib/notifications-api", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@/lib/notifications-api")>();
  return {
    ...actual,
    notificationsApi: { ...actual.notificationsApi, listOutbox, markOutboxSent, skipOutbox, skipAllOutbox },
  };
});

vi.mock("next/navigation", () => ({
  useRouter: () => ({ replace: vi.fn(), push: vi.fn() }),
  usePathname: () => "/app/send",
}));

const STAFF = ["dashboard.view", "messages.send"];

function row(overrides: Partial<OutboxRow> = {}): OutboxRow {
  return {
    id: "m1",
    createdAt: "2026-12-22T03:41:00Z",
    channel: "WHATSAPP",
    phone: "9876500001",
    waLink: "https://wa.me/919876500001?text=Dear%20Lata%20Rao",
    recipientName: "Lata Rao",
    templateKey: "attendance.absence",
    language: "en",
    body: "Dear Lata Rao, Asha Rao (Class 5 A) was marked absent today.",
    relatedType: "student",
    relatedId: "st1",
    relatedLabel: "Asha Rao (Class 5 A)",
    ...overrides,
  };
}

const PAGE: OutboxPage = {
  items: [
    row(),
    row({
      id: "m2",
      phone: "9876500002",
      waLink: "https://wa.me/919876500002?text=Fee",
      recipientName: "Uma Iyer",
      templateKey: "fees.reminder",
      body: "Fee reminder for Bala.",
      relatedLabel: "Bala Iyer (Class 5 A)",
    }),
  ],
  page: 0,
  size: 25,
  total: 2,
  byTemplate: { "attendance.absence": 1, "fees.reminder": 1 },
  mode: "OWN_PHONE",
};

beforeEach(() => {
  listOutbox.mockResolvedValue(PAGE);
  markOutboxSent.mockResolvedValue({ id: "m1", status: "SENT", sentAt: "2026-12-22T04:00:00Z", sentByName: "Admin" });
  skipOutbox.mockResolvedValue({ id: "m2", status: "SKIPPED", sentAt: null, sentByName: null });
  skipAllOutbox.mockResolvedValue({ skipped: 2 });
});

describe("PhoneOutboxView", () => {
  it("lists waiting messages with a WhatsApp link that fills in the number and text", async () => {
    renderAs(STAFF, <PhoneOutboxView />);
    const items = await screen.findAllByTestId("outbox-item");
    expect(items).toHaveLength(2);
    expect(screen.getByText("2 messages waiting")).toBeInTheDocument();
    const first = within(items[0]);
    expect(first.getByText("Lata Rao")).toBeInTheDocument();
    expect(first.getByText("9876500001")).toBeInTheDocument();
    expect(first.getByText(/was marked absent today/)).toBeInTheDocument();
    const link = first.getByRole("link", { name: "Send on WhatsApp: Lata Rao" });
    expect(link).toHaveAttribute("href", "https://wa.me/919876500001?text=Dear%20Lata%20Rao");
    expect(link).toHaveAttribute("target", "_blank");
    expect(screen.getByRole("button", { name: "All (2)" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Fee reminder (1)" })).toBeInTheDocument();
  });

  it("marks a message sent after it was opened in WhatsApp", async () => {
    const user = userEvent.setup();
    renderAs(STAFF, <PhoneOutboxView />);
    const items = await screen.findAllByTestId("outbox-item");
    const link = within(items[0]).getByRole("link", { name: "Send on WhatsApp: Lata Rao" });
    link.addEventListener("click", (e) => e.preventDefault());
    await user.click(link);
    expect(within(items[0]).getByText(/Tap Done so it is marked as sent/)).toBeInTheDocument();
    await user.click(within(items[0]).getByRole("button", { name: "Done: Lata Rao" }));
    expect(markOutboxSent).toHaveBeenCalledWith("m1");
    await waitFor(() => expect(listOutbox).toHaveBeenCalledTimes(2));
    expect(await screen.findByText("Marked as sent.")).toBeInTheDocument();
  });

  it("skips one message, filters by kind, and skips all after asking", async () => {
    const user = userEvent.setup();
    renderAs(STAFF, <PhoneOutboxView />);
    const items = await screen.findAllByTestId("outbox-item");
    await user.click(within(items[1]).getByRole("button", { name: "Skip: Uma Iyer" }));
    expect(skipOutbox).toHaveBeenCalledWith("m2");

    await user.click(screen.getByRole("button", { name: "Fee reminder (1)" }));
    await waitFor(() => expect(listOutbox).toHaveBeenLastCalledWith("fees.reminder", 0, 25));

    await user.click(screen.getByRole("button", { name: "Skip all" }));
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).getByText(/1 message will not be sent/)).toBeInTheDocument();
    await user.click(within(dialog).getByRole("button", { name: "Skip all" }));
    expect(skipAllOutbox).toHaveBeenCalledWith("fees.reminder");
    expect(await screen.findByText("2 messages skipped.")).toBeInTheDocument();
  });

  it("explains when the school is not in Own phone mode", async () => {
    listOutbox.mockResolvedValue({ ...PAGE, items: [], total: 0, byTemplate: {}, mode: "AUTOMATIC" });
    renderAs(STAFF, <PhoneOutboxView />);
    expect(await screen.findByTestId("outbox-mode-note")).toHaveTextContent(/sends WhatsApp messages automatically/);
    expect(screen.getByTestId("outbox-empty")).toBeInTheDocument();
  });
});
