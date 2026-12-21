package com.akshara.billing;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import com.akshara.support.BillingFixtures;
import com.akshara.support.IntegrationTest;
import com.akshara.support.TestApi;
import com.akshara.support.TestApi.School;
import com.akshara.support.TestApi.Session;

/**
 * Billing while Akshara is not registered for GST ({@code akshara.billing.gst-registered = false}): invoices, upgrade
 * quotes and upgrade invoices carry no GST, the total is the plan price alone, payments settle them, and both Billing
 * pages say GST is off.
 */
@TestPropertySource(properties = "akshara.billing.gst-registered=false")
class GstOffIT extends IntegrationTest {

    private BillingFixtures billing;
    private Session root;
    private School school;
    private Session admin;
    private String base;
    private LocalDate today;

    @BeforeEach
    void schoolOnTrial() throws Exception {
        billing = new BillingFixtures(api);
        root = billing.root();
        school = api.signup();
        admin = api.login(school);
        base = BillingFixtures.school(school.tenantId());
        today = BillingDay.today();
    }

    @Test
    void anInvoiceWithoutGstIsThePlanPriceAloneInAnyStateAndCanBePaid() throws Exception {
        for (String state : new String[] {"36", "27"}) {
            School other = state.equals("36") ? school : api.signup();
            String account = BillingFixtures.school(other.tenantId());
            billing.details(root, other.tenantId(), state, null);
            // 250 students x Rs 200 = Rs 50,000, and nothing on top.
            String invoiceId = billing.start(root, other.tenantId(), "GROWTH", "YEARLY", 250, null);
            api.get(account, root.accessToken())
                    .andExpect(jsonPath("$.gstRegistered").value(false))
                    .andExpect(jsonPath("$.unpaidPaise").value(50_000_00));
            api.get(account + "/invoices/" + invoiceId, root.accessToken())
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.taxSplit").value("NONE"))
                    .andExpect(jsonPath("$.taxablePaise").value(50_000_00))
                    .andExpect(jsonPath("$.cgstRateBp").value(0))
                    .andExpect(jsonPath("$.sgstRateBp").value(0))
                    .andExpect(jsonPath("$.igstRateBp").value(0))
                    .andExpect(jsonPath("$.cgstPaise").value(0))
                    .andExpect(jsonPath("$.sgstPaise").value(0))
                    .andExpect(jsonPath("$.igstPaise").value(0))
                    .andExpect(jsonPath("$.totalPaise").value(50_000_00))
                    .andExpect(jsonPath("$.amountInWords").value("Rupees Fifty Thousand Only"))
                    // Not a tax invoice, so the placeholder GSTIN does not make it a "sample".
                    .andExpect(jsonPath("$.sample").value(false));

            billing.pay(root, other.tenantId(), invoiceId);
            api.get(account + "/invoices/" + invoiceId, root.accessToken())
                    .andExpect(jsonPath("$.status").value("PAID"))
                    .andExpect(jsonPath("$.paidPaise").value(50_000_00))
                    .andExpect(jsonPath("$.balancePaise").value(0));
        }
        api.get("/api/billing", admin.accessToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gstRegistered").value(false))
                .andExpect(jsonPath("$.invoices[0].totalPaise").value(50_000_00))
                .andExpect(jsonPath("$.invoices[0].status").value("PAID"));
    }

    @Test
    void anUpgradeQuoteAndItsInvoiceCarryNoGst() throws Exception {
        billing.details(root, school.tenantId(), "36", null);
        LocalDate start = today.minusDays(100);
        billing.start(root, school.tenantId(), "STARTER", "YEARLY", 100, start.toString());

        LocalDate end = start.plusYears(1).minusDays(1);
        long periodDays = ChronoUnit.DAYS.between(start, end) + 1;
        long remaining = ChronoUnit.DAYS.between(today, end) + 1;
        long unit = BigDecimal.valueOf(200_00 - 83_00).multiply(BigDecimal.valueOf(remaining))
                .divide(BigDecimal.valueOf(periodDays), 0, RoundingMode.HALF_UP).longValueExact();
        long taxable = unit * 100;

        api.get("/api/billing/plan/quote?plan=GROWTH", admin.accessToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kind").value("UPGRADE"))
                .andExpect(jsonPath("$.taxablePaise").value(taxable))
                .andExpect(jsonPath("$.totalPaise").value(taxable));
        api.post("/api/billing/plan", admin.accessToken(), """
                {"plan":"GROWTH"}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoices[0].kind").value("UPGRADE"))
                .andExpect(jsonPath("$.invoices[0].totalPaise").value(taxable));
        String upgradeId = TestApi.read(api.get("/api/billing", admin.accessToken()), "$.invoices[0].id");
        api.get("/api/billing/invoices/" + upgradeId, admin.accessToken())
                .andExpect(jsonPath("$.taxSplit").value("NONE"))
                .andExpect(jsonPath("$.totalPaise").value(taxable));
    }
}
