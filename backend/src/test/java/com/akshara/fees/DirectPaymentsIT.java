package com.akshara.fees;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.akshara.support.FeeFixtures;
import com.akshara.support.FeeFixtures.Heads;
import com.akshara.support.IntegrationTest;
import com.akshara.support.SchoolFixtures;
import com.akshara.support.TestApi;
import com.akshara.support.TestApi.School;
import com.akshara.support.TestApi.Session;

/**
 * Fees paid straight to the school: the school's own UPI ID and bank account, a parent's "I have paid" with the
 * reference, and the accountant confirming it (one receipt) or turning it down. Nothing goes through Rapolus.
 */
class DirectPaymentsIT extends IntegrationTest {

    private School school;
    private Session admin;
    private Session parent;
    private String arjun;
    private String other;
    private final String today = LocalDate.now(ZoneId.of("Asia/Kolkata")).toString();

    @BeforeEach
    void schoolWithAParent() throws Exception {
        school = api.signup();
        admin = api.login(school);
        SchoolFixtures fixtures = new SchoolFixtures(api);
        FeeFixtures fees = new FeeFixtures(api, mvc);
        String yearId = fixtures.currentYear(admin);
        String class5 = fixtures.schoolClass(admin, "Class 5");
        String class5A = fixtures.section(admin, class5, "A", 40);
        arjun = fixtures.student(admin, class5A, "D-1", "Arjun", "Sharma", "Anitha Sharma", "9876500001");
        other = fixtures.student(admin, class5A, "D-2", "Kabir", "Khan", "Imran Khan", "9876500005");
        Heads heads = fees.defaultHeads(admin);
        fees.publishedStructure(admin, yearId, class5, heads);
        String mother = TestApi.read(api.get("/api/students/" + arjun, admin.accessToken()), "$.guardians[0].id");
        api.post("/api/students/" + arjun + "/guardians/" + mother + "/sign-in", admin.accessToken(), """
                {"mode":"CREATE","email":"%s","password":"%s"}""".formatted(email("anitha"), TestApi.PASSWORD))
                .andExpect(status().isOk());
        parent = api.login(school.code(), email("anitha"), TestApi.PASSWORD);
    }

    private String email(String name) {
        return name + "@" + school.code() + ".akshara.test";
    }

    @Test
    void theSchoolSetsItsOwnUpiAndBankAndParentsSeeThem() throws Exception {
        String base = "/api/me/children/" + arjun + "/fees";
        api.get(base + "/pay-options", parent.accessToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.online").value(true))
                .andExpect(jsonPath("$.upiId").doesNotExist());
        // Checked before saving.
        api.put("/api/fees/payment-settings", admin.accessToken(), """
                {"upiId":"not a upi"}""").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.upiId").exists());
        api.put("/api/fees/payment-settings", admin.accessToken(), """
                {"upiId":"srisai@okicici","upiName":"Sri Sai Vidya Niketan","bankAccountName":"Sri Sai Vidya Niketan",
                 "bankAccountNumber":"123","bankIfsc":"SBIN0001234"}""").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.bankAccountNumber").exists());
        api.put("/api/fees/payment-settings", admin.accessToken(), """
                {"upiId":"srisai@okicici","upiName":"Sri Sai Vidya Niketan","bankAccountName":"Sri Sai Vidya Niketan",
                 "bankName":"State Bank of India","bankAccountNumber":"3012 4567 8901","bankIfsc":"sbin0001234"}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bankAccountNumber").value("301245678901"))
                .andExpect(jsonPath("$.bankIfsc").value("SBIN0001234"));
        api.get(base + "/pay-options", parent.accessToken())
                .andExpect(jsonPath("$.upiId").value("srisai@okicici"))
                .andExpect(jsonPath("$.bankIfsc").value("SBIN0001234"));
        // Only the school's fee managers change them; a teacher cannot even read them; another parent's child is 404.
        api.createUser(admin, "Teacher", email("teacher"), List.of("TEACHER"));
        Session teacher = api.login(school.code(), email("teacher"), TestApi.PASSWORD);
        api.put("/api/fees/payment-settings", teacher.accessToken(), "{}").andExpect(status().isForbidden());
        api.put("/api/fees/payment-settings", parent.accessToken(), "{}").andExpect(status().isForbidden());
        api.get("/api/me/children/" + other + "/fees/pay-options", parent.accessToken())
                .andExpect(status().isNotFound());
        // Another school never sees them.
        School second = api.signup();
        api.get("/api/fees/payment-settings", api.login(second).accessToken())
                .andExpect(jsonPath("$.upiId").doesNotExist());
    }

    @Test
    void aParentSaysTheyPaidAndTheAccountantConfirmsItOnce() throws Exception {
        String base = "/api/me/children/" + arjun + "/fees";
        // The school does not take UPI yet.
        api.post(base + "/claims", parent.accessToken(), claim("UPI", "UTR4001", 11_500_00, today))
                .andExpect(status().isBadRequest());
        api.put("/api/fees/payment-settings", admin.accessToken(), """
                {"upiId":"srisai@okicici","upiName":"Sri Sai Vidya Niketan"}""").andExpect(status().isOk());

        // A future date, or more than is due, is refused.
        api.post(base + "/claims", parent.accessToken(),
                claim("UPI", "UTR4001", 11_500_00, LocalDate.parse(today).plusDays(1).toString()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.paidOn").exists());
        api.post(base + "/claims", parent.accessToken(), claim("UPI", "UTR4001", 99_999_999_00L, today))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.amountPaise").exists());

        String id = TestApi.read(api.post(base + "/claims", parent.accessToken(),
                claim("UPI", "UTR 4001", 11_500_00, today))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.reference").value("UTR4001")), "$.id");
        // The same reference is not sent twice.
        api.post(base + "/claims", parent.accessToken(), claim("UPI", "utr4001", 500_00, today))
                .andExpect(status().isConflict());

        api.get("/api/fees/claims/count", admin.accessToken()).andExpect(jsonPath("$.pending").value(1));
        api.get("/api/fees/claims", admin.accessToken())
                .andExpect(jsonPath("$[0].studentName").value("Arjun Sharma"))
                .andExpect(jsonPath("$[0].amountPaise").value(11_500_00));
        api.get("/api/fees/claims", parent.accessToken()).andExpect(status().isForbidden());

        api.post("/api/fees/claims/" + id + "/confirm", admin.accessToken(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.receiptNo").exists());
        api.post("/api/fees/claims/" + id + "/confirm", admin.accessToken(), null).andExpect(status().isConflict());
        api.get("/api/fees/claims/count", admin.accessToken()).andExpect(jsonPath("$.pending").value(0));

        // One receipt, by UPI with the reference, and the parent sees it.
        String receiptId = TestApi.read(api.get(base + "/claims", parent.accessToken())
                .andExpect(jsonPath("$[0].status").value("CONFIRMED")), "$[0].receiptId");
        api.get(base + "/receipts/" + receiptId, parent.accessToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("UPI"))
                .andExpect(jsonPath("$.reference").value("UTR4001"))
                .andExpect(jsonPath("$.amountPaise").value(11_500_00));
    }

    @Test
    void aClaimTheSchoolCannotFindIsTurnedDownWithAReason() throws Exception {
        String base = "/api/me/children/" + arjun + "/fees";
        api.put("/api/fees/payment-settings", admin.accessToken(), """
                {"bankAccountName":"Sri Sai Vidya Niketan","bankAccountNumber":"301245678901",
                 "bankIfsc":"SBIN0001234"}""").andExpect(status().isOk());
        String id = TestApi.read(api.post(base + "/claims", parent.accessToken(),
                claim("BANK_TRANSFER", "NEFT998877", 5_000_00, today)).andExpect(status().isCreated()), "$.id");
        api.post("/api/fees/claims/" + id + "/reject", admin.accessToken(), "{}").andExpect(status().isBadRequest());
        api.post("/api/fees/claims/" + id + "/reject", admin.accessToken(), """
                {"reason":"Not in the bank statement"}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        api.get(base + "/claims", parent.accessToken())
                .andExpect(jsonPath("$[0].rejectReason").value("Not in the bank statement"));
        // A turned-down reference may be sent again (for example after a typo).
        api.post(base + "/claims", parent.accessToken(), claim("BANK_TRANSFER", "NEFT998877", 5_000_00, today))
                .andExpect(status().isCreated());
        api.get("/api/fees/students/" + arjun, admin.accessToken())
                .andExpect(jsonPath("$.receipts.length()").value(0));
    }

    private static String claim(String mode, String reference, long amountPaise, String paidOn) {
        return """
                {"mode":"%s","reference":"%s","amountPaise":%d,"paidOn":"%s"}"""
                .formatted(mode, reference, amountPaise, paidOn);
    }
}
