import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

const info = vi.fn();
vi.mock("@/lib/demo-api", () => ({ demoApi: { info: () => info() } }));

import { DemoLogins } from "./demo-logins";

describe("DemoLogins", () => {
  beforeEach(() => info.mockReset());

  it("shows the demo school's code, password and roles, and fills the form for a role", async () => {
    info.mockResolvedValue({
      enabled: true,
      schoolCode: "demo",
      password: "Demo@12345",
      logins: [
        { role: "admin", email: "admin@demo.rapolus.test" },
        { role: "teacher", email: "teacher@demo.rapolus.test" },
      ],
    });
    const onPick = vi.fn();
    render(<DemoLogins onPick={onPick} />);
    expect(await screen.findByText("Try the demo school")).toBeInTheDocument();
    expect(screen.getByText("demo")).toBeInTheDocument();
    expect(screen.getByText("Demo@12345")).toBeInTheDocument();

    await userEvent.click(screen.getByRole("button", { name: "Teacher" }));
    expect(onPick).toHaveBeenCalledWith("demo", "teacher@demo.rapolus.test", "Demo@12345");
    expect(screen.getByRole("status")).toHaveTextContent("Filled in for Teacher. Press Sign in.");
  });

  it("shows nothing while the demo is off or unreachable", async () => {
    info.mockResolvedValue({ enabled: false, schoolCode: null, password: null, logins: [] });
    const { container } = render(<DemoLogins onPick={vi.fn()} />);
    await vi.waitFor(() => expect(info).toHaveBeenCalled());
    expect(container).toBeEmptyDOMElement();
  });
});
