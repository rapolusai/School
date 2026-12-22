package com.akshara.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.akshara.platform.TenantStatus;
import com.akshara.support.BillingFixtures;
import com.akshara.support.IntegrationTest;
import com.akshara.support.SchoolFixtures;
import com.akshara.support.TestApi;
import com.akshara.support.TestApi.School;
import com.akshara.support.TestApi.Session;

import tools.jackson.databind.json.JsonMapper;

/**
 * Akshara sells one plan with every feature. A school on it cannot move to the old Growth or Enterprise plans; a
 * school still on one of them moves to the one plan at its next renewal. A cancellation ends the subscription at the
 * period's end and can be taken back. The Super Admin sees each change, and each is audited.
 */
class PlanChangeIT extends IntegrationTest {

    @Autowired
    BillingRenewals renewals;

    private final JsonMapper json = JsonMapper.builder().build();

    private BillingFixtures billing;
    private Session root;
    private School school;
    private Session admin;
    private String account;
    private LocalDate today;

    @BeforeEach
    void school() throws Exception {
        billing = new BillingFixtures(api);
        root = billing.root();
        school = api.signup();
        admin = api.login(school);
        account = BillingFixtures.school(school.tenantId());
        today = BillingDay.today();
        billing.details(root, school.tenantId(), "36", null);
    }

    @Test
    void aSchoolOnTheOnePlanHasEveryFeatureAndCannotMoveToAnOldPlan() throws Exception {
        billing.start(root, school.tenantId(), "STARTER", "YEARLY", 100, today.minusDays(100).toString());
        // Every feature is open to a paying school on the one plan.
        api.get("/api/library/rules", admin.accessToken()).andExpect(status().isOk());

        api.get("/api/billing/plan/quote?plan=STARTER", admin.accessToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kind").value("SAME"))
                .andExpect(jsonPath("$.totalPaise").value(0))
                .andExpect(jsonPath("$.allowed").value(true));
        for (String old : List.of("GROWTH", "ENTERPRISE")) {
            api.get("/api/billing/plan/quote?plan=" + old, admin.accessToken())
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.plan").exists());
            api.post("/api/billing/plan", admin.accessToken(), """
                    {"plan":"%s"}""".formatted(old))
                    .andExpect(status().isBadRequest());
        }
        // Choosing the plan it is on changes nothing.
        api.post("/api/billing/plan", admin.accessToken(), """
                {"plan":"STARTER"}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plan").value("STARTER"))
                .andExpect(jsonPath("$.invoices.length()").value(1));
        api.get(account, root.accessToken())
                .andExpect(jsonPath("$.school.plan").value("STARTER"))
                .andExpect(jsonPath("$.subscription.nextInvoiceTaxablePaise").value(9_999_00));
    }

    @Test
    void aSchoolOnAnOldPlanMovesToTheOnePlanAtItsNextRenewalWithEveryStudentBilled() throws Exception {
        SchoolFixtures fixtures = new SchoolFixtures(api);
        fixtures.currentYear(admin);
        String classFive = fixtures.schoolClass(admin, "Class 5");
        String section = fixtures.section(admin, classFive, "A", 400);
        api.post("/api/students/import?dryRun=false", admin.accessToken(), csv(1, 300)).andExpect(status().isOk());
        fixtures.student(admin, section, "DG/301", "One", "More", "Parent", "9700000301");
        // A monthly subscription on the old Growth plan whose period ends yesterday is renewed today.
        billing.start(root, school.tenantId(), "GROWTH", "MONTHLY", 301, today.minusMonths(1).toString());
        LocalDate nextPeriod = today.minusMonths(1).plusMonths(1);
        String renewalsJobDay = nextPeriod.toString();

        // No student limit any more, so the move fits.
        api.get("/api/billing/plan/quote?plan=STARTER", admin.accessToken())
                .andExpect(jsonPath("$.kind").value("DOWNGRADE"))
                .andExpect(jsonPath("$.allowed").value(true))
                .andExpect(jsonPath("$.effectiveOn").value(renewalsJobDay));
        // 301 students: the 151–350 slab, ₹14,999 a year, ₹1,499.90 a month, on any plan.
        api.post("/api/billing/plan", admin.accessToken(), """
                {"plan":"STARTER"}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plan").value("GROWTH"))
                .andExpect(jsonPath("$.subscription.pendingPlan").value("STARTER"))
                .andExpect(jsonPath("$.subscription.nextInvoiceTaxablePaise").value(1_499_90))
                .andExpect(jsonPath("$.invoices.length()").value(1));
        api.get(account, root.accessToken()).andExpect(jsonPath("$.subscription.pendingPlan").value("STARTER"));
        // Withdrawn, and scheduled again.
        api.delete("/api/billing/plan/pending", admin.accessToken())
                .andExpect(status().isOk()).andExpect(jsonPath("$.subscription.pendingPlan").doesNotExist());
        api.post("/api/billing/plan", admin.accessToken(), """
                {"plan":"STARTER"}""").andExpect(status().isOk());

        // The renewal applies it: the one plan from the next period, every student still billed.
        BillingRenewals.Outcome outcome = renewals.runFor(school.tenantId(), today, Instant.now());
        assertThat(outcome.renewed()).isTrue();
        assertThat(renewals.runFor(school.tenantId(), today, Instant.now()).changed()).isFalse();
        api.get("/api/billing", admin.accessToken())
                .andExpect(jsonPath("$.plan").value("STARTER"))
                .andExpect(jsonPath("$.subscription.pendingPlan").doesNotExist())
                .andExpect(jsonPath("$.subscription.billedStudents").value(301))
                .andExpect(jsonPath("$.invoices[0].plan").value("STARTER"))
                .andExpect(jsonPath("$.invoices[0].periodStart").value(renewalsJobDay))
                .andExpect(jsonPath("$.invoices[0].totalPaise").value(
                        GstMath.tax(1_499_90L, "36", "36").totalPaise()));
        api.get("/api/audit-events?limit=30", admin.accessToken())
                .andExpect(jsonPath("$[*].action").value(org.hamcrest.Matchers.hasItems(
                        "subscription.downgrade_scheduled", "subscription.downgrade_withdrawn",
                        "subscription.downgraded", "subscription.renewed")));
    }

    @Test
    void aCancellationEndsTheSubscriptionWithItsPeriodAndCanBeTakenBackUntilThen() throws Exception {
        LocalDate start = today.minusDays(10);
        billing.pay(root, school.tenantId(),
                billing.start(root, school.tenantId(), "GROWTH", "MONTHLY", 50, start.toString()));
        LocalDate end = start.plusMonths(1).minusDays(1);
        long daysToEnd = ChronoUnit.DAYS.between(today, end);

        api.post("/api/billing/cancel", admin.accessToken(), """
                {"reason":"Moving to another system"}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subscription.cancelAtPeriodEnd").value(true));
        api.get(account, root.accessToken())
                .andExpect(jsonPath("$.subscription.cancelAtPeriodEnd").value(true))
                .andExpect(jsonPath("$.subscription.cancelRequestedAt").exists());
        // The Super Admin cannot invoice the next period while it stands.
        api.post(account + "/invoices", root.accessToken(), "{}").andExpect(status().isConflict());
        api.post("/api/billing/resume", admin.accessToken(), "{}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subscription.cancelAtPeriodEnd").value(false));
        api.post("/api/billing/cancel", admin.accessToken(), null).andExpect(status().isOk());

        // Until the period ends nothing happens; the day after, the school is suspended instead of renewed.
        assertThat(run(daysToEnd).changed()).isFalse();
        BillingRenewals.Outcome ended = run(daysToEnd + 1);
        assertThat(ended.statusAfter()).isEqualTo(TenantStatus.SUSPENDED);
        assertThat(ended.renewed()).isFalse();
        assertThat(run(daysToEnd + 1).changed()).isFalse();
        api.get(account, root.accessToken())
                .andExpect(jsonPath("$.school.status").value("SUSPENDED"))
                .andExpect(jsonPath("$.invoices.length()").value(1))
                .andExpect(jsonPath("$.suspension.reason").value(org.hamcrest.Matchers.containsString("cancelled")));

        // Reactivated by the Super Admin, the school carries on (and renews again).
        api.post(account + "/reactivate", root.accessToken(), "{}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.school.status").value("ACTIVE"))
                .andExpect(jsonPath("$.subscription.cancelAtPeriodEnd").value(false));
        Session again = api.login(school);
        api.get("/api/audit-events?limit=30", again.accessToken())
                .andExpect(jsonPath("$[*].action").value(org.hamcrest.Matchers.hasItems(
                        "subscription.cancel_scheduled", "subscription.cancel_withdrawn", "subscription.ended")));
    }

    @Test
    void aTrialStaysOnTheOnePlanAndOnlyTheSchoolAdminMayChangeIt() throws Exception {
        api.post("/api/billing/plan", admin.accessToken(), """
                {"plan":"ENTERPRISE"}""")
                .andExpect(status().isBadRequest());
        api.post("/api/billing/plan", admin.accessToken(), """
                {"plan":"STARTER"}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plan").value("STARTER"))
                .andExpect(jsonPath("$.status").value("TRIAL"))
                .andExpect(jsonPath("$.invoices.length()").value(0));
        api.get("/api/billing/plan/quote?plan=STARTER", admin.accessToken())
                .andExpect(jsonPath("$.kind").value("SAME")).andExpect(jsonPath("$.allowed").value(true));
        // A trial can be cancelled (and taken back): see SubscriptionCancellationIT.
        api.post("/api/billing/cancel", admin.accessToken(), "{}").andExpect(status().isOk())
                .andExpect(jsonPath("$.cancellation.trial").value(true));
        api.post("/api/billing/resume", admin.accessToken(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.cancellation").doesNotExist());
        api.post("/api/billing/plan", admin.accessToken(), """
                {"plan":"NOPE"}""").andExpect(status().isBadRequest());

        // Accountants, other roles and the platform console may not change it.
        String email = "accountant@" + school.code() + ".akshara.test";
        api.createUser(admin, "Accountant Member", email, List.of("ACCOUNTANT"));
        Session accountant = api.login(school.code(), email, TestApi.PASSWORD);
        api.post("/api/billing/plan", accountant.accessToken(), """
                {"plan":"STARTER"}""").andExpect(status().isForbidden());
        api.post("/api/billing/cancel", accountant.accessToken(), "{}").andExpect(status().isForbidden());
        api.post("/api/billing/plan", root.accessToken(), """
                {"plan":"STARTER"}""").andExpect(status().isForbidden());

        // Another school is not touched.
        School other = api.signup();
        api.get(BillingFixtures.school(other.tenantId()), root.accessToken())
                .andExpect(jsonPath("$.school.plan").value("STARTER"));
        api.get(account, root.accessToken()).andExpect(jsonPath("$.school.plan").value("STARTER"));
    }

    // ------------------------------------------------------------------ helpers

    private BillingRenewals.Outcome run(long daysAhead) {
        return renewals.runFor(school.tenantId(), today.plusDays(daysAhead),
                Instant.now().plus(Duration.ofDays(daysAhead)));
    }

    private String csv(int from, int count) throws Exception {
        StringBuilder csv = new StringBuilder(PlanLimitsIT.CSV_HEADER).append('\n');
        for (int n = from; n < from + count; n++) {
            csv.append(String.format(Locale.ROOT, "DG/%d,Student%d,,2015-01-01,M,Class 5,A,Parent %d,MOTHER,98%08d,%n",
                    n, n, n, n));
        }
        return json.writeValueAsString(Map.of("csv", csv.toString()));
    }
}
