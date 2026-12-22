import { fireEvent, screen, waitFor } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { renderAsSuperAdmin, renderInSchool } from "@/test/billing-fixtures";
import { PlatformWhatsAppView } from "./platform-whatsapp-view";
import { WhatsAppCard } from "./whatsapp-card";
import { missingPlaceholders, WordingView } from "./wording-view";

const api = vi.hoisted(() => ({
  settings: vi.fn(),
  requestPack: vi.fn(),
  cancelPack: vi.fn(),
  overview: vi.fn(),
  packPaid: vi.fn(),
  platformCancelPack: vi.fn(),
  list: vi.fn(),
  save: vi.fn(),
  reset: vi.fn(),
}));
vi.mock("@/lib/direct-pay-api", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@/lib/direct-pay-api")>();
  return {
    ...actual,
    whatsAppApi: { ...actual.whatsAppApi, ...api },
    templatesApi: { list: api.list, save: api.save, reset: api.reset },
  };
});

const settings = { mode: "RAPOLUS", credits: 42, packMessages: 1000, packPricePaise: 49_900, waitingInOutbox: 0, openPack: null };
const pack = { id: "p1", messages: 1000, pricePaise: 49_900, requestedAt: "2026-12-22T10:00:00Z", requestedBy: "Lakshmi Rao" };

describe("buying and seeing WhatsApp messages", () => {
  beforeEach(() => Object.values(api).forEach((f) => f.mockReset()));

  it("lets the school admin ask for a pack, and shows it waiting", async () => {
    api.settings.mockResolvedValue(settings);
    api.requestPack.mockResolvedValue({ ...settings, openPack: pack });
    renderInSchool(["settings.manage", "messages.read"], <WhatsAppCard />);
    fireEvent.click(await screen.findByTestId("whatsapp-buy"));
    await waitFor(() => expect(api.requestPack).toHaveBeenCalled());
    api.settings.mockResolvedValue({ ...settings, openPack: pack });
    expect(await screen.findByTestId("whatsapp-pack-open")).toHaveTextContent("requested by Lakshmi Rao");
  });

  it("does not offer staff who only read messages a way to buy", async () => {
    api.settings.mockResolvedValue(settings);
    renderInSchool(["messages.read"], <WhatsAppCard />);
    expect(await screen.findByTestId("whatsapp-credits")).toHaveTextContent("42 WhatsApp messages left");
    expect(screen.queryByTestId("whatsapp-buy")).not.toBeInTheDocument();
  });

  it("lists every school for the Super Admin and marks a pack paid with its reference", async () => {
    api.overview.mockResolvedValue([
      { schoolId: "s1", school: "Sri Sai", code: "sri", status: "TRIAL", mode: "RAPOLUS", credits: 0, usedLast30Days: 120, openPack: pack },
      { schoolId: "s2", school: "Green Valley", code: "gv", status: "ACTIVE", mode: "OWN", credits: 100, usedLast30Days: 0, openPack: null },
    ]);
    api.packPaid.mockResolvedValue(settings);
    renderAsSuperAdmin(<PlatformWhatsAppView />);
    expect(await screen.findByTestId("platform-wa-summary")).toHaveTextContent("2 schools · 1 packs waiting · 1 low");
    fireEvent.click(screen.getByRole("button", { name: /Mark paid/ }));
    expect(api.packPaid).not.toHaveBeenCalled();
    fireEvent.change(screen.getByLabelText("Payment reference"), { target: { value: "UPI 4471" } });
    fireEvent.click(screen.getByRole("button", { name: /Mark paid/ }));
    await waitFor(() => expect(api.packPaid).toHaveBeenCalledWith("s1", "p1", "UPI 4471"));
  });

  it("lets the school reword a message but keeps the words the app fills in", async () => {
    expect(missingPlaceholders("Hi {guardian}", ["guardian", "student"])).toEqual(["student"]);
    api.list.mockResolvedValue([
      { key: "attendance.absence", defaultText: "Dear {guardian}, {student} was absent.", text: null,
        placeholders: ["guardian", "student"], updatedBy: null, updatedAt: null },
    ]);
    api.save.mockResolvedValue({});
    renderInSchool(["settings.manage"], <WordingView />);
    fireEvent.click(await screen.findByRole("button", { name: /Edit/ }));
    const box = screen.getByLabelText("Message text");
    fireEvent.change(box, { target: { value: "Namaste {guardian}, your child was absent." } });
    fireEvent.click(screen.getByRole("button", { name: "Save wording" }));
    expect(await screen.findByText(/Keep \{student\}/)).toBeInTheDocument();
    expect(api.save).not.toHaveBeenCalled();
    fireEvent.change(box, { target: { value: "Namaste {guardian}, {student} was absent today." } });
    fireEvent.click(screen.getByRole("button", { name: "Save wording" }));
    await waitFor(() => expect(api.save).toHaveBeenCalledWith("attendance.absence", "Namaste {guardian}, {student} was absent today."));
  });
});
