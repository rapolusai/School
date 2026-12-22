package com.akshara.billing;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.akshara.support.BillingFixtures;
import com.akshara.support.IntegrationTest;
import com.akshara.support.SchoolFixtures;
import com.akshara.support.TestApi.School;
import com.akshara.support.TestApi.Session;

import tools.jackson.databind.json.JsonMapper;

/**
 * The one plan has every module and no student limit, so a paying school is never stopped by its plan, whichever
 * plan code (old or new) it is on. The enforcement code stays in place for any future plan that limits something.
 */
class PlanLimitsIT extends IntegrationTest {

    static final String CSV_HEADER = "admission_no,first_name,last_name,date_of_birth,gender,class,section,"
            + "guardian_name,guardian_relation,guardian_phone,guardian_email";

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void aPayingSchoolHasEveryModuleAndNoStudentLimit() throws Exception {
        BillingFixtures billing = new BillingFixtures(api);
        Session root = billing.root();
        School school = api.signup();
        Session admin = api.login(school);
        SchoolFixtures fixtures = new SchoolFixtures(api);
        fixtures.currentYear(admin);
        String classFive = fixtures.schoolClass(admin, "Class 5");
        String sectionA = fixtures.section(admin, classFive, "A", 400);
        api.post("/api/students/import?dryRun=false", admin.accessToken(), csv(1, 300))
                .andExpect(status().isOk()).andExpect(jsonPath("$.created").value(300));

        billing.details(root, school.tenantId(), "36", null);
        billing.start(root, school.tenantId(), "STARTER", "YEARLY", 300, null);
        api.get("/api/billing/plan-access", admin.accessToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plan").value("STARTER"))
                .andExpect(jsonPath("$.enforced").value(true))
                .andExpect(jsonPath("$.maxStudents").isEmpty())
                .andExpect(jsonPath("$.excludedFeatures.length()").value(0))
                .andExpect(jsonPath("$.lockedModules.length()").value(0))
                .andExpect(jsonPath("$.activeStudents").value(300));

        // Every module is open: transport, library, inventory and report cards too.
        for (String path : List.of("/api/transport/vehicles", "/api/library/rules", "/api/inventory/lookups",
                "/api/me/library")) {
            api.get(path, admin.accessToken()).andExpect(jsonPath("$.type").doesNotExist());
        }
        api.get("/api/exams/report-cards?sectionId=x", admin.accessToken()).andExpect(status().isBadRequest());

        // No student limit: more by hand and by file are accepted (the price follows the slab at the next invoice).
        api.post("/api/students", admin.accessToken(), SchoolFixtures.studentJson(sectionA, "CAP/301", "One", "More",
                "Parent", "9700000301", null))
                .andExpect(status().isCreated());
        api.post("/api/students/import?dryRun=false", admin.accessToken(), csv(400, 2))
                .andExpect(status().isOk());
        api.get("/api/billing/plan-access", admin.accessToken()).andExpect(jsonPath("$.activeStudents").value(303));
        // The platform console has no school plan.
        api.get("/api/billing/plan-access", root.accessToken()).andExpect(status().isNotFound());
    }

    @Test
    void aSchoolOnAnOldPlanHasEveryModuleToo() throws Exception {
        BillingFixtures billing = new BillingFixtures(api);
        Session root = billing.root();
        School growth = api.signup();
        Session admin = api.login(growth);
        billing.paying(root, growth.tenantId(), "36");
        for (String path : List.of("/api/transport/vehicles", "/api/library/rules", "/api/inventory/lookups")) {
            api.get(path, admin.accessToken()).andExpect(status().isOk());
        }
        api.get("/api/billing/plan-access", admin.accessToken())
                .andExpect(jsonPath("$.plan").value("GROWTH"))
                .andExpect(jsonPath("$.lockedModules.length()").value(0))
                .andExpect(jsonPath("$.maxStudents").isEmpty());
    }

    private String csv(int from, int count) throws Exception {
        StringBuilder csv = new StringBuilder(CSV_HEADER).append('\n');
        for (int n = from; n < from + count; n++) {
            csv.append(String.format(Locale.ROOT, "CAP/%d,Student%d,,2015-01-01,M,Class 5,A,Parent %d,MOTHER,98%08d,%n",
                    n, n, n, n));
        }
        return json.writeValueAsString(Map.of("csv", csv.toString()));
    }
}
