import { describe, expect, it } from "vitest";
import { upiLink, waLink } from "./direct-pay-api";

describe("payment and WhatsApp links", () => {
  it("fills the school's UPI ID, name and amount into a UPI link", () => {
    const link = upiLink("sssv@okhdfcbank", "Sri Sai Vidya", 11_500_00, "Fees Arjun Rao");
    expect(link.startsWith("upi://pay?")).toBe(true);
    const params = new URLSearchParams(link.slice("upi://pay?".length));
    expect(params.get("pa")).toBe("sssv@okhdfcbank");
    expect(params.get("pn")).toBe("Sri Sai Vidya");
    expect(params.get("am")).toBe("11500.00");
    expect(params.get("cu")).toBe("INR");
    expect(params.get("tn")).toBe("Fees Arjun Rao");
    expect(link).not.toContain("+");
  });

  it("opens WhatsApp for an Indian mobile number with the text ready", () => {
    expect(waLink("98765 00001", "Hello & welcome")).toBe("https://wa.me/919876500001?text=Hello%20%26%20welcome");
    expect(waLink("+91 98765 00001", "Hi")).toBe("https://wa.me/919876500001?text=Hi");
  });
});
