import { expect, test, type APIRequestContext, type Page } from "@playwright/test";
import { adminCredentials, expectNoHorizontalScroll, loginViaApi, loginViaUi, newSchool, signupViaApi } from "./support/helpers";

/**
 * A school pays its Rapolus invoice by UPI or bank transfer and sends the UTR; the Super Admin confirms it and the
 * invoice is paid. Needs the Super Admin (E2E_PLATFORM_EMAIL / E2E_PLATFORM_PASSWORD) and Rapolus's pay-to details on
 * the API (BILLING_PAY_*); skipped without them. SHOT_DIR saves screenshots of each step.
 */
const PLATFORM_EMAIL = process.env.E2E_PLATFORM_EMAIL ?? "";
const PLATFORM_PASSWORD = process.env.E2E_PLATFORM_PASSWORD ?? "";
const SHOTS = process.env.SHOT_DIR ?? "";

test.skip(!PLATFORM_EMAIL || !PLATFORM_PASSWORD, "Set E2E_PLATFORM_EMAIL and E2E_PLATFORM_PASSWORD to run");

async function shot(page: Page, name: string) {
  if (SHOTS) await page.screenshot({ path: `${SHOTS}/${name}.png`, fullPage: true });
}

async function platformToken(request: APIRequestContext): Promise<string> {
  const res = await request.post("/api/platform/auth/login", { data: { email: PLATFORM_EMAIL, password: PLATFORM_PASSWORD } });
  expect(res.status(), await res.text()).toBe(200);
  return ((await res.json()) as { accessToken: string }).accessToken;
}

test("a school pays Rapolus by bank transfer, sends the UTR, and the Super Admin confirms it", async ({ browser, request }) => {
  const school = newSchool("upi");
  const { tenantId } = await signupViaApi(request, school);
  const headers = { Authorization: `Bearer ${await platformToken(request)}` };
  const base = `/api/platform/billing/schools/${tenantId}`;
  expect((await request.put(`${base}/details`, { headers, data: { legalName: "E2E Trust", address: "1 Test Road", stateCode: "36", gstin: null } })).status()).toBe(200);
  const started = await request.post(`${base}/subscription`, { headers, data: { plan: "STARTER", billingCycle: "YEARLY", billedStudents: 10 } });
  expect(started.status(), await started.text()).toBe(201);
  const invoice = ((await started.json()) as { invoices: { id: string; invoiceNo: string }[] }).invoices[0];

  const token = await loginViaApi(request, adminCredentials(school));
  const payments = await (await request.get("/api/billing/payments", { headers: { Authorization: `Bearer ${token}` } })).json();
  test.skip(!payments.payTo, "Set BILLING_PAY_* on the API to run");

  for (const [label, viewport] of [["desktop", { width: 1280, height: 900 }], ["mobile", { width: 390, height: 844 }]] as const) {
    const context = await browser.newContext({ viewport });
    const page = await context.newPage();
    await loginViaUi(page, adminCredentials(school));
    await page.waitForURL(/\/app\//);
    await page.goto(`/app/billing/invoices/${encodeURIComponent(invoice.id)}`);
    const box = page.getByTestId("pay-rapolus");
    await expect(box).toContainText("to Rapolus");
    await expect(page.getByTestId("pay-rapolus-upi").getByRole("img", { name: /QR code/ })).toBeVisible();
    await expect(page.getByTestId("pay-rapolus-bank")).toContainText(payments.payTo.bankIfsc);
    await expectNoHorizontalScroll(page);
    await shot(page, `pay-rapolus-${label}`);
    if (label === "desktop") {
      await page.getByTestId("pay-rapolus-claim").click();
      await page.getByLabel("Paid by").selectOption("BANK_TRANSFER");
      await page.getByLabel(/reference/i).first().fill(`UTR${Date.now()}`);
      await shot(page, "pay-rapolus-form");
      await page.getByRole("button", { name: "Send to Rapolus" }).click();
      await expect(page.getByTestId("pay-rapolus-waiting")).toBeVisible();
      await shot(page, "pay-rapolus-sent");
    }
    await context.close();
  }

  // The Super Admin sees it on the renewals list and on the school's page, and confirms it.
  const admin = await (await browser.newContext({ viewport: { width: 1280, height: 900 } })).newPage();
  await admin.goto("/login");
  await admin.getByRole("button", { name: "Super Admin sign in" }).click();
  await admin.getByLabel("Email", { exact: true }).fill(PLATFORM_EMAIL);
  await admin.getByLabel("Password", { exact: true }).fill(PLATFORM_PASSWORD);
  await admin.getByRole("button", { name: "Sign in", exact: true }).click();
  await expect(admin).toHaveURL(/\/app\/platform\/schools$/);
  await admin.goto("/app/platform/billing");
  await admin.getByRole("radio", { name: /Payment to confirm/ }).check();
  await expect(admin.getByTestId("renewals-table")).toContainText(school.schoolName);
  await shot(admin, "superadmin-renewals");
  await admin.goto(`/app/platform/schools/${tenantId}`);
  await expect(admin.getByTestId("account-claims")).toBeVisible();
  await admin.getByTestId("account-claims").scrollIntoViewIfNeeded();
  await shot(admin, "superadmin-claims");
  await admin.getByTestId("claim-confirm").click();
  await expect(admin.getByTestId("account-claims")).toContainText("Confirmed");
  await shot(admin, "superadmin-confirmed");

  const after = await request.get(`/api/billing/invoices/${invoice.id}`, { headers: { Authorization: `Bearer ${token}` } });
  expect(((await after.json()) as { status: string }).status).toBe("PAID");
});
