package com.akshara.billing;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

import com.akshara.support.BillingFixtures;
import com.akshara.support.FeeFixtures;
import com.akshara.support.IntegrationTest;
import com.akshara.support.TestApi;
import com.akshara.support.TestApi.School;
import com.akshara.support.TestApi.Session;

/**
 * Paying Rapolus by UPI or bank transfer: the school sees where to pay, sends the UTR, and the Super Admin confirms it
 * (the invoice is paid) or turns it down with a reason. Another school never sees or decides the claim.
 */
class SubscriptionPaymentClaimsIT extends IntegrationTest {

    @Test
    void theSchoolSendsTheUtrAndTheSuperAdminConfirmsIt() throws Exception {
        BillingFixtures billing = new BillingFixtures(api);
        Session root = billing.root();
        School school = api.signup();
        Session admin = api.login(school);
        String invoice = billing.paying(root, school.tenantId(), "36");
        long total = Long.parseLong(TestApi.read(api.get("/api/billing/invoices/" + invoice, admin.accessToken()),
                "$.totalPaise"));

        api.get("/api/billing/payments", admin.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.payTo.upiId").value("rapolus.test@okbank"))
                .andExpect(jsonPath("$.payTo.bankIfsc").value("TEST0000001"))
                .andExpect(jsonPath("$.claims.length()").value(0));

        // Nothing more than is due, no future date, a reference of some length.
        api.post("/api/billing/invoices/" + invoice + "/claims", admin.accessToken(), claim(total + 100, "UTR1234567"))
                .andExpect(status().isBadRequest());
        api.post("/api/billing/invoices/" + invoice + "/claims", admin.accessToken(), """
                {"amountPaise":%d,"mode":"UPI","reference":"UTR1234567","paidOn":"%s"}"""
                .formatted(total, FeeFixtures.today().plusDays(2))).andExpect(status().isBadRequest());

        String claimId = TestApi.read(api.post("/api/billing/invoices/" + invoice + "/claims", admin.accessToken(),
                claim(total, "UTR 1234 5678")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.reference").value("UTR12345678")), "$.id");
        // One open claim per invoice, and a reference counts once.
        api.post("/api/billing/invoices/" + invoice + "/claims", admin.accessToken(), claim(total, "UTR99999999"))
                .andExpect(status().isConflict());

        // Another school can neither see nor decide it.
        School other = api.signup();
        api.get("/api/billing/payments", api.login(other).accessToken())
                .andExpect(jsonPath("$.claims.length()").value(0));
        api.post(BillingFixtures.school(other.tenantId()) + "/claims/" + claimId + "/confirm", root.accessToken(), "")
                .andExpect(status().isNotFound());
        // The school cannot confirm its own payment.
        api.post(BillingFixtures.school(school.tenantId()) + "/claims/" + claimId + "/confirm", admin.accessToken(),
                "").andExpect(status().isForbidden());

        // The Super Admin sees it waiting on the renewals list, then confirms it.
        String renewals = api.get("/api/platform/billing/renewals", root.accessToken()).andReturn().getResponse()
                .getContentAsString();
        org.assertj.core.api.Assertions.assertThat(renewals).contains("PAYMENT_TO_CONFIRM")
                .contains(school.tenantId().toString());
        api.post(BillingFixtures.school(school.tenantId()) + "/claims/" + claimId + "/confirm", root.accessToken(), "")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"));
        api.get("/api/billing/invoices/" + invoice, admin.accessToken())
                .andExpect(jsonPath("$.status").value("PAID"));
        api.post(BillingFixtures.school(school.tenantId()) + "/claims/" + claimId + "/reject", root.accessToken(), """
                {"reason":"Too late"}""").andExpect(status().isConflict());
    }

    @Test
    void aPaymentNotFoundIsTurnedDownWithAReasonAndCanBeSentAgain() throws Exception {
        BillingFixtures billing = new BillingFixtures(api);
        Session root = billing.root();
        School school = api.signup();
        Session admin = api.login(school);
        String invoice = billing.paying(root, school.tenantId(), "29");
        long total = Long.parseLong(TestApi.read(api.get("/api/billing/invoices/" + invoice, admin.accessToken()),
                "$.totalPaise"));
        String claimId = TestApi.read(api.post("/api/billing/invoices/" + invoice + "/claims", admin.accessToken(),
                claim(total, "WRONGUTR1")).andExpect(status().isCreated()), "$.id");

        api.post(BillingFixtures.school(school.tenantId()) + "/claims/" + claimId + "/reject", root.accessToken(), """
                {"reason":"No such UTR in our bank statement"}""")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REJECTED"));
        api.get("/api/billing/payments", admin.accessToken())
                .andExpect(jsonPath("$.claims[0].status").value("REJECTED"))
                .andExpect(jsonPath("$.claims[0].rejectReason").value("No such UTR in our bank statement"));
        api.get("/api/billing/invoices/" + invoice, admin.accessToken())
                .andExpect(jsonPath("$.status").value("ISSUED"));
        // The school can send the right reference now (the turned-down one no longer blocks it).
        api.post("/api/billing/invoices/" + invoice + "/claims", admin.accessToken(), claim(total, "WRONGUTR1"))
                .andExpect(status().isCreated());
    }

    private static String claim(long amountPaise, String reference) {
        return """
                {"amountPaise":%d,"mode":"BANK_TRANSFER","reference":"%s","paidOn":"%s","note":"Paid from SBI"}"""
                .formatted(amountPaise, reference, FeeFixtures.today());
    }
}
