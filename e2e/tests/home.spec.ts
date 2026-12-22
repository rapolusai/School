import { expect, test } from "@playwright/test";

test.describe("public home page", () => {
  test("shows a visitor what Rapolus does and leads to the free trial and to sign-in", async ({ page }) => {
    await page.goto("/");
    await expect(page.getByRole("heading", { level: 1 })).toContainText("Run your whole school from");
    // Prices come from the same public plan list as sign-up.
    await expect(page.getByTestId("home-plans")).toContainText("₹9,999");

    await page.getByTestId("home-start-trial").click();
    await expect(page).toHaveURL(/\/signup$/);

    await page.goto("/");
    await page.getByTestId("home-sign-in").click();
    await expect(page).toHaveURL(/\/login$/);
    await expect(page.getByLabel("School code")).toBeVisible();

    // The sign-in panel links back to the home page.
    await page.getByRole("link", { name: "Rapolus School Cloud: back to the home page" }).click();
    await expect(page).toHaveURL(/\/$/);
  });
});
