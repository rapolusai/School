import { expect, test } from "@playwright/test";

test.describe("public home page", () => {
  test("shows a visitor what Akshara does and leads to the free trial and to sign-in", async ({ page }) => {
    await page.goto("/");
    await expect(page.getByRole("heading", { level: 1 })).toHaveText("Run the whole school from one register.");
    // Prices come from the same public plan list as sign-up.
    await expect(page.getByTestId("home-plans")).toContainText("per student a year");

    await page.getByRole("tab", { name: "Accountant" }).click();
    await expect(page.getByTestId("home-role-panel")).toContainText("Collect fees and print receipts");

    await page.getByTestId("home-start-trial").click();
    await expect(page).toHaveURL(/\/signup$/);

    await page.goto("/");
    await page.getByRole("link", { name: "Sign in to your school" }).click();
    await expect(page).toHaveURL(/\/login$/);
    await expect(page.getByLabel("School code")).toBeVisible();
  });
});
