import { screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { renderInSchool } from "@/test/billing-fixtures";
import { creditLevel, SimulatedNote, WhatsAppCreditsChip, WhatsAppLowBanner } from "./whatsapp-credits";

const { settings } = vi.hoisted(() => ({ settings: vi.fn() }));
vi.mock("@/lib/direct-pay-api", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@/lib/direct-pay-api")>();
  return { ...actual, whatsAppApi: { ...actual.whatsAppApi, settings } };
});

const base = { mode: "RAPOLUS", credits: 320, packMessages: 1000, packPricePaise: 49_900, waitingInOutbox: 0, openPack: null };

describe("WhatsApp credits in the app", () => {
  beforeEach(() => settings.mockReset());

  it("grades the balance", () => {
    expect(creditLevel(320)).toBe("ok");
    expect(creditLevel(49)).toBe("low");
    expect(creditLevel(0)).toBe("empty");
  });

  it("shows the balance in the top bar and no banner while there are plenty", async () => {
    settings.mockResolvedValue(base);
    renderInSchool(["settings.manage"], <><WhatsAppCreditsChip /><WhatsAppLowBanner pathname="/app/dashboard" /></>);
    expect(await screen.findByTestId("whatsapp-chip")).toHaveTextContent("WhatsApp 320 left");
    expect(screen.queryByTestId("whatsapp-low")).not.toBeInTheDocument();
  });

  it("warns when the balance is low and when it has run out", async () => {
    settings.mockResolvedValue({ ...base, credits: 42 });
    const { unmount } = renderInSchool(["settings.manage"], <WhatsAppLowBanner pathname="/app/dashboard" />);
    expect(await screen.findByTestId("whatsapp-low")).toHaveTextContent("Only 42 WhatsApp messages left");
    unmount();
    settings.mockResolvedValue({ ...base, credits: 0 });
    renderInSchool(["settings.manage"], <WhatsAppLowBanner pathname="/app/attendance" />);
    expect(await screen.findByTestId("whatsapp-low")).toHaveTextContent("WhatsApp messages have run out");
  });

  it("counts messages to send from the school's own WhatsApp, and shows nothing with WhatsApp off", async () => {
    settings.mockResolvedValue({ ...base, mode: "OWN", waitingInOutbox: 3 });
    const { unmount } = renderInSchool(["settings.manage"], <WhatsAppCreditsChip />);
    expect(await screen.findByTestId("whatsapp-chip")).toHaveTextContent("WhatsApp: 3 to send");
    unmount();
    settings.mockResolvedValue({ ...base, mode: "OFF" });
    renderInSchool(["settings.manage"], <WhatsAppCreditsChip />);
    await new Promise((r) => setTimeout(r, 20));
    expect(screen.queryByTestId("whatsapp-chip")).not.toBeInTheDocument();
  });

  it("says messages are only recorded until WhatsApp really sends, then says nothing", async () => {
    settings.mockResolvedValue({ ...base, sendingLive: false });
    const { unmount } = renderInSchool(["settings.manage"], <SimulatedNote />);
    expect(await screen.findByTestId("simulated-note")).toHaveTextContent("until WhatsApp is connected");
    unmount();
    settings.mockResolvedValue({ ...base, sendingLive: true });
    renderInSchool(["settings.manage"], <SimulatedNote />);
    await new Promise((r) => setTimeout(r, 20));
    expect(screen.queryByTestId("simulated-note")).not.toBeInTheDocument();
  });
});
