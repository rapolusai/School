import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";

import { TextField } from "./field";

describe("TextField", () => {
  it("lets a password be shown and hidden again", async () => {
    const user = userEvent.setup();
    render(
      <TextField label="Password" type="password" defaultValue="secret-123" />,
    );
    const input = screen.getByLabelText("Password");
    expect(input).toHaveAttribute("type", "password");

    await user.click(screen.getByRole("button", { name: "Show password" }));
    expect(input).toHaveAttribute("type", "text");

    await user.click(screen.getByRole("button", { name: "Hide password" }));
    expect(input).toHaveAttribute("type", "password");
  });

  it("shows no eye button on other fields", () => {
    render(<TextField label="Email" type="email" />);
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
  });
});
