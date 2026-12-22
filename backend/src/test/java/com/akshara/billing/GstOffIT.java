package com.akshara.billing;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import com.akshara.support.BillingFixtures;
import com.akshara.support.IntegrationTest;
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
            // 250 students: the 151–350 slab, Rs 14,999 a year, and nothing on top.
            String invoiceId = billing.start(root, other.tenantId(), "GROWTH", "YEARLY", 250, null);
            api.get(account, root.accessToken())
                    .andExpect(jsonPath("$.gstRegistered").value(false))
                    .andExpect(jsonPath("$.unpaidPaise").value(14_999_00));
            api.get(account + "/invoices/" + invoiceId, root.accessToken())
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.taxSplit").value("NONE"))
                    .andExpect(jsonPath("$.taxablePaise").value(14_999_00))
                    .andExpect(jsonPath("$.cgstRateBp").value(0))
                    .andExpect(jsonPath("$.sgstRateBp").value(0))
                    .andExpect(jsonPath("$.igstRateBp").value(0))
                    .andExpect(jsonPath("$.cgstPaise").value(0))
                    .andExpect(jsonPath("$.sgstPaise").value(0))
                    .andExpect(jsonPath("$.igstPaise").value(0))
                    .andExpect(jsonPath("$.totalPaise").value(14_999_00))
                    .andExpect(jsonPath("$.amountInWords").value("Rupees Fourteen Thousand Nine Hundred Ninety Nine Only"))
                    // Not a tax invoice, so the placeholder GSTIN does not make it a "sample".
                    .andExpect(jsonPath("$.sample").value(false));

            billing.pay(root, other.tenantId(), invoiceId);
            api.get(account + "/invoices/" + invoiceId, root.accessToken())
                    .andExpect(jsonPath("$.status").value("PAID"))
                    .andExpect(jsonPath("$.paidPaise").value(14_999_00))
                    .andExpect(jsonPath("$.balancePaise").value(0));
        }
        api.get("/api/billing", admin.accessToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gstRegistered").value(false))
                .andExpect(jsonPath("$.invoices[0].totalPaise").value(14_999_00))
                .andExpect(jsonPath("$.invoices[0].status").value("PAID"));
    }

    @Test
    void theNextInvoiceOfAPayingSchoolCarriesNoGstAndOldPlansCannotBeChosen() throws Exception {
        billing.details(root, school.tenantId(), "36", null);
        billing.start(root, school.tenantId(), "STARTER", "YEARLY", 100, null);
        api.get("/api/billing", admin.accessToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subscription.nextInvoiceTaxablePaise").value(9_999_00))
                .andExpect(jsonPath("$.invoices[0].totalPaise").value(9_999_00));
        api.get("/api/billing/plan/quote?plan=STARTER", admin.accessToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kind").value("SAME"))
                .andExpect(jsonPath("$.totalPaise").value(0));
        api.get("/api/billing/plan/quote?plan=GROWTH", admin.accessToken())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.plan").exists());
    }
}
