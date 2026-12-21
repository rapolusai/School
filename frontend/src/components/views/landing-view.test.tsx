import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { AuthContext, type AuthContextValue } from "@/lib/auth";
import type { Me, PlanView } from "@/lib/types";
import { LandingView } from "./landing-view";

const replace = vi.fn();
vi.mock("next/navigation", () => ({
  useRouter: () => ({ replace, push: vi.fn(), refresh: vi.fn(), back: vi.fn(), prefetch: vi.fn() }),
  usePathname: () => "/",
}));

const publicPlans = vi.fn();
vi.mock("@/lib/billing-api", () => ({ billingApi: { publicPlans: () => publicPlans() } }));

const PLANS: PlanView[] = [
  {
    plan: "STARTER",
    pricePerStudentPerYearPaise: 12000,
    pricePerStudentPerMonthPaise: 1000,
    maxStudents: 500,
    maxBranches: 1,
    features: ["core"],
    notIncluded: [],
    popular: false,
    schools: null,
  },
  {
    plan: "GROWTH",
    pricePerStudentPerYearPaise: 20000,
    pricePerStudentPerMonthPaise: 1667,
    maxStudents: 1500,
    maxBranches: 3,
    features: ["everything_starter", "exams_timetable"],
    notIncluded: [],
    popular: true,
    schools: null,
  },
];

function renderWith(status: AuthContextValue["status"], me: Me | null = null) {
  const value = {
    status,
    me,
    accessToken: me ? "t" : null,
    login: vi.fn(),
    platformLogin: vi.fn(),
    logout: vi.fn(),
    reloadMe: vi.fn(),
  } as unknown as AuthContextValue;
  return render(
    <AuthContext.Provider value={value}>
      <LandingView />
    </AuthContext.Provider>,
  );
}

describe("LandingView", () => {
  beforeEach(() => {
    replace.mockReset();
    publicPlans.mockReset();
  });

  it("shows a visitor the headline, the way in, and the live plan prices", async () => {
    publicPlans.mockResolvedValue(PLANS);
    renderWith("anonymous");
    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent("Run the whole school from one register.");
    expect(screen.getByTestId("home-start-trial")).toHaveAttribute("href", "/signup");
    expect(screen.getAllByRole("link", { name: "Sign in" })[0]).toHaveAttribute("href", "/login");

    const plans = await screen.findByTestId("home-plans");
    await within(plans).findByText("₹200");
    expect(plans).toHaveTextContent("₹120");
    expect(plans).toHaveTextContent("Most popular");
    expect(plans).toHaveTextContent("Up to 1,500 students");
    expect(replace).not.toHaveBeenCalled();
  });

  it("lists the plans by name when the price list cannot be fetched", async () => {
    publicPlans.mockRejectedValue(new Error("offline"));
    renderWith("anonymous");
    const plans = screen.getByTestId("home-plans");
    expect(within(plans).getAllByRole("heading", { level: 3 })).toHaveLength(3);
  });

  it("switches what each role sees, also with the arrow keys", async () => {
    publicPlans.mockResolvedValue(PLANS);
    const user = userEvent.setup();
    renderWith("anonymous");
    expect(screen.getByTestId("home-role-panel")).toHaveTextContent("Approve leave");
    await user.click(screen.getByRole("tab", { name: "Parent" }));
    expect(screen.getByRole("tab", { name: "Parent" })).toHaveAttribute("aria-selected", "true");
    expect(screen.getByTestId("home-role-panel")).toHaveTextContent("Fee dues and receipts");
    await user.keyboard("{ArrowRight}");
    expect(screen.getByRole("tab", { name: "Student" })).toHaveFocus();
    expect(screen.getByTestId("home-role-panel")).toHaveTextContent("Today's timetable and homework");
  });

  it("sends someone already signed in on to the app", () => {
    publicPlans.mockResolvedValue(PLANS);
    renderWith("authenticated", { id: "u1", name: "A", email: "a@b.c", roles: [], permissions: [], platformAdmin: false, tenant: null } as Me);
    expect(replace).toHaveBeenCalledWith("/app");
  });
});
