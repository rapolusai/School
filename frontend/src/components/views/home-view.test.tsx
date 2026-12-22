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

const SLABS = [
  { upToStudents: 150, yearlyPricePaise: 9_999_00, monthlyPricePaise: 999_90 },
  { upToStudents: 350, yearlyPricePaise: 14_999_00, monthlyPricePaise: 1_499_90 },
  { upToStudents: 700, yearlyPricePaise: 17_999_00, monthlyPricePaise: 1_799_90 },
  { upToStudents: 1500, yearlyPricePaise: 24_999_00, monthlyPricePaise: 2_499_90 },
  { upToStudents: 2500, yearlyPricePaise: 39_999_00, monthlyPricePaise: 3_999_90 },
];

// What the public catalogue sends: only the one plan schools can choose.
const PLANS: PlanView[] = [
  {
    plan: "STARTER",
    offered: true,
    slabs: SLABS,
    aboveTopSlabPerStudentPerYearPaise: 16_00,
    maxStudents: null,
    maxBranches: null,
    features: ["all_modules"],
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
    expect(within(plans).getByText("₹9,999")).toBeInTheDocument();
    expect(within(plans).getByText("₹14,999")).toBeInTheDocument();
    expect(within(plans).getByText("Unlimited students · unlimited branches")).toBeInTheDocument();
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
