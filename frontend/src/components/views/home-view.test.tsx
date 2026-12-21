import { render, screen, within } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { AuthContext, type AuthContextValue } from "@/lib/auth";
import type { Me, PlanView } from "@/lib/types";
import { HomeView } from "./home-view";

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
      <HomeView />
    </AuthContext.Provider>,
  );
}

describe("HomeView", () => {
  beforeEach(() => {
    replace.mockReset();
    publicPlans.mockReset();
  });

  it("shows a visitor the headline, the way in, and the live plan prices", async () => {
    publicPlans.mockResolvedValue(PLANS);
    renderWith("anonymous");
    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent("Run your whole school from");
    expect(screen.getByTestId("home-start-trial")).toHaveAttribute("href", "/signup");
    expect(screen.getByTestId("home-sign-in")).toHaveAttribute("href", "/login");
    const plans = await screen.findByTestId("home-plans");
    expect(within(plans).getByText("₹120")).toBeInTheDocument();
    expect(within(plans).getByText("₹200")).toBeInTheDocument();
    expect(replace).not.toHaveBeenCalled();
  });

  it("still shows the page when the plan list cannot be loaded", async () => {
    publicPlans.mockRejectedValue(new Error("offline"));
    renderWith("anonymous");
    expect(screen.getByRole("heading", { level: 1 })).toBeInTheDocument();
    await vi.waitFor(() => expect(publicPlans).toHaveBeenCalled());
    expect(screen.queryByTestId("home-plans")).not.toBeInTheDocument();
  });

  it("sends someone already signed in on to the app", () => {
    publicPlans.mockResolvedValue([]);
    renderWith("authenticated", { name: "Lakshmi" } as unknown as Me);
    expect(replace).toHaveBeenCalledWith("/app");
  });
});
