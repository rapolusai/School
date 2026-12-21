package com.akshara.billing;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import com.akshara.support.BillingFixtures;
import com.akshara.support.IntegrationTest;
import com.akshara.support.TestApi;
import com.akshara.support.TestApi.School;
import com.akshara.support.TestApi.Session;

/**
 * Akshara before it registers for GST ({@code akshara.billing.seller.gst-registered=false}, the default): invoices add
 * no GST, show no seller GSTIN and are not marked as samples; the total is students × price. Same state or another
 * state makes no difference. The school and the Super Admin are told prices carry no GST, the school pays exactly the
 * invoice total, and an upgrade quote adds nothing either.
 */
@TestPropertySource(properties = "akshara.billing.seller.gst-registered=false")
class NoGstIT extends IntegrationTest {

    @Test
    void invoicesAddNoGstAndShowNoSellerGstin() throws Exception {
        BillingFixtures billing = new BillingFixtures(api);
        Session root = billing.root();
        for (String state : new String[] {"36", "29"}) {
            School school = api.signup();
            Session admin = api.login(school);
            // 100 students × ₹200 a year (Growth) = ₹20,000, and nothing more.
            String invoiceId = billing.paying(root, school.tenantId(), state);

            api.get(BillingFixtures.school(school.tenantId()) + "/invoices/" + invoiceId, root.accessToken())
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.gstCharged").value(false))
                    .andExpect(jsonPath("$.sample").value(false))
                    .andExpect(jsonPath("$.seller.gstin").isEmpty())
                    .andExpect(jsonPath("$.taxablePaise").value(20_000_00))
                    .andExpect(jsonPath("$.cgstPaise").value(0))
                    .andExpect(jsonPath("$.sgstPaise").value(0))
                    .andExpect(jsonPath("$.igstPaise").value(0))
                    .andExpect(jsonPath("$.cgstRateBp").value(0))
                    .andExpect(jsonPath("$.sgstRateBp").value(0))
                    .andExpect(jsonPath("$.igstRateBp").value(0))
                    .andExpect(jsonPath("$.totalPaise").value(20_000_00))
                    .andExpect(jsonPath("$.amountInWords").value("Rupees Twenty Thousand Only"));

            api.get("/api/billing", admin.accessToken())
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.gstRegistered").value(false))
                    .andExpect(jsonPath("$.invoices[0].totalPaise").value(20_000_00));
            api.get("/api/billing/invoices/" + invoiceId, admin.accessToken())
                    .andExpect(jsonPath("$.gstCharged").value(false))
                    .andExpect(jsonPath("$.totalPaise").value(20_000_00));
            api.get(BillingFixtures.school(school.tenantId()), root.accessToken())
                    .andExpect(jsonPath("$.gstRegistered").value(false))
                    .andExpect(jsonPath("$.unpaidPaise").value(20_000_00));

            // Paying the invoice's total settles it in full.
            billing.pay(root, school.tenantId(), invoiceId);
            api.get("/api/billing/invoices/" + invoiceId, admin.accessToken())
                    .andExpect(jsonPath("$.status").value("PAID"))
                    .andExpect(jsonPath("$.balancePaise").value(0));
        }
    }

    @Test
    void anUpgradeQuoteAndItsInvoiceAddNoGst() throws Exception {
        BillingFixtures billing = new BillingFixtures(api);
        Session root = billing.root();
        School school = api.signup();
        Session admin = api.login(school);
        billing.details(root, school.tenantId(), "36", null);
        billing.start(root, school.tenantId(), "STARTER", "YEARLY", 100,
                com.akshara.support.FeeFixtures.today().minusDays(100).toString());

        String taxable = TestApi.read(api.get("/api/billing/plan/quote?plan=GROWTH", admin.accessToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kind").value("UPGRADE")), "$.taxablePaise");
        api.get("/api/billing/plan/quote?plan=GROWTH", admin.accessToken())
                .andExpect(jsonPath("$.totalPaise").value(Long.parseLong(taxable)));

        api.post("/api/billing/plan", admin.accessToken(), """
                {"plan":"GROWTH"}""").andExpect(status().isOk());
        String upgradeId = TestApi.read(api.get("/api/billing", admin.accessToken()), "$.invoices[0].id");
        api.get("/api/billing/invoices/" + upgradeId, admin.accessToken())
                .andExpect(jsonPath("$.kind").value("UPGRADE"))
                .andExpect(jsonPath("$.gstCharged").value(false))
                .andExpect(jsonPath("$.taxablePaise").value(Long.parseLong(taxable)))
                .andExpect(jsonPath("$.totalPaise").value(Long.parseLong(taxable)));
    }
}
