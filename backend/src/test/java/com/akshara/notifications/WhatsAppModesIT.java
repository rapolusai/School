package com.akshara.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.akshara.support.BillingFixtures;
import com.akshara.support.IntegrationTest;
import com.akshara.support.SchoolFixtures;
import com.akshara.support.TestApi;
import com.akshara.support.TestApi.School;
import com.akshara.support.TestApi.Session;

/**
 * The school's WhatsApp choice: Rapolus WhatsApp counts each message off the school's balance (100 free), the school's
 * own WhatsApp puts messages in an outbox staff send with one tap, and off sends nothing on WhatsApp at all.
 */
class WhatsAppModesIT extends IntegrationTest {

    @Autowired
    MessageDispatcher dispatcher;

    private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
    private School school;
    private Session admin;
    private String section;
    private String asha;
    private String bala;

    @BeforeEach
    void schoolWithStudents() throws Exception {
        school = api.signup();
        admin = api.login(school);
        SchoolFixtures fixtures = new SchoolFixtures(api);
        fixtures.year(admin, "This year", today.minusDays(100).toString(), today.plusDays(200).toString(), true);
        section = fixtures.section(admin, fixtures.schoolClass(admin, "Class 5"), "A", null);
        asha = TestApi.read(api.post("/api/students", admin.accessToken(), SchoolFixtures.studentJson(section, "W-1",
                "Asha", "Rao", "Lata Rao", "9876500001", 1)).andExpect(status().isCreated()), "$.id");
        bala = TestApi.read(api.post("/api/students", admin.accessToken(), SchoolFixtures.studentJson(section, "W-2",
                "Bala", "Iyer", "Uma Iyer", "9876500002", 2)).andExpect(status().isCreated()), "$.id");
        // Messages go at once, whatever the time of day the test runs.
        api.put("/api/notifications/settings", admin.accessToken(), """
                {"absenceAlertsEnabled":true,"absenceAlertChannel":"WHATSAPP_SMS","alertLanguage":"en",
                 "quietHoursEnabled":false,"quietHoursStart":"21:00","quietHoursEnd":"07:00"}""")
                .andExpect(status().isOk());
    }

    private void bothAbsent() throws Exception {
        api.put("/api/attendance/registers/" + section + "/" + today, admin.accessToken(), """
                {"entries":[{"studentId":"%s","status":"ABSENT"},{"studentId":"%s","status":"ABSENT"}]}"""
                .formatted(asha, bala)).andExpect(status().isOk()).andExpect(jsonPath("$.alertsQueued").value(2));
    }

    private void dispatch() {
        dispatcher.dispatchSchool(school.tenantId(), java.time.Instant.now());
    }

    @Test
    void rapolusWhatsAppCountsEachMessageAgainstTheBalance() throws Exception {
        api.get("/api/whatsapp", admin.accessToken())
                .andExpect(jsonPath("$.mode").value("RAPOLUS"))
                .andExpect(jsonPath("$.credits").value(100))
                .andExpect(jsonPath("$.packMessages").value(1000));
        bothAbsent();
        dispatch();
        api.get("/api/messages?channel=WHATSAPP&status=SIMULATED", admin.accessToken())
                .andExpect(jsonPath("$.total").value(2));
        api.get("/api/whatsapp", admin.accessToken()).andExpect(jsonPath("$.credits").value(98));

        // The Super Admin adds a pack; nobody else can.
        BillingFixtures billing = new BillingFixtures(api);
        Session root = billing.root();
        api.post("/api/platform/schools/" + school.tenantId() + "/whatsapp/credits", admin.accessToken(), """
                {"messages":1000}""").andExpect(status().isForbidden());
        api.post("/api/platform/schools/" + school.tenantId() + "/whatsapp/credits", root.accessToken(), """
                {"messages":1000}""").andExpect(status().isOk()).andExpect(jsonPath("$.credits").value(1098));
    }

    @Test
    void withNoMessagesLeftNothingIsSentOnWhatsApp() throws Exception {
        api.put("/api/whatsapp", admin.accessToken(), """
                {"mode":"RAPOLUS"}""").andExpect(status().isOk());
        // Spend the balance down to one message by hand.
        try (java.sql.Connection c = ownerConnection(); java.sql.PreparedStatement ps = c.prepareStatement(
                "update notifications.whatsapp_settings set credits = 1 where tenant_id = ?")) {
            ps.setObject(1, school.tenantId());
            assertThat(ps.executeUpdate()).isEqualTo(1);
        }
        bothAbsent();
        dispatch();
        api.get("/api/messages?channel=WHATSAPP&status=SIMULATED", admin.accessToken())
                .andExpect(jsonPath("$.total").value(1));
        api.get("/api/messages?channel=WHATSAPP&status=SKIPPED", admin.accessToken())
                .andExpect(jsonPath("$.total").value(1));
        api.get("/api/whatsapp", admin.accessToken()).andExpect(jsonPath("$.credits").value(0));
    }

    @Test
    void theSchoolsOwnWhatsAppPutsMessagesInTheOutbox() throws Exception {
        api.createUser(admin, "Teacher", "teacher@" + school.code() + ".akshara.test", List.of("TEACHER"));
        Session teacher = api.login(school.code(), "teacher@" + school.code() + ".akshara.test", TestApi.PASSWORD);
        api.put("/api/whatsapp", teacher.accessToken(), """
                {"mode":"OWN"}""").andExpect(status().isForbidden());
        api.put("/api/whatsapp", admin.accessToken(), """
                {"mode":"OWN"}""").andExpect(status().isOk()).andExpect(jsonPath("$.mode").value("OWN"));
        bothAbsent();
        dispatch();
        String outbox = api.get("/api/whatsapp/outbox", admin.accessToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        assertThat(outbox).contains("9876500001").contains("was marked absent");
        api.get("/api/whatsapp", admin.accessToken())
                .andExpect(jsonPath("$.waitingInOutbox").value(2))
                .andExpect(jsonPath("$.credits").value(100));
        api.get("/api/whatsapp/outbox", teacher.accessToken()).andExpect(status().isForbidden());

        String first = TestApi.read(api.get("/api/whatsapp/outbox", admin.accessToken()), "$[0].id");
        api.post("/api/whatsapp/outbox/" + first + "/sent", admin.accessToken(), null)
                .andExpect(status().isNoContent());
        api.post("/api/whatsapp/outbox/" + first + "/sent", admin.accessToken(), null)
                .andExpect(status().isNotFound());
        api.get("/api/whatsapp/outbox", admin.accessToken()).andExpect(jsonPath("$.length()").value(1));
        api.get("/api/messages?channel=WHATSAPP&status=SENT", admin.accessToken())
                .andExpect(jsonPath("$.total").value(1));
    }

    @Test
    void withWhatsAppOffNothingGoesOnWhatsAppAndNoSmsIsSentInstead() throws Exception {
        api.put("/api/whatsapp", admin.accessToken(), """
                {"mode":"OFF"}""").andExpect(status().isOk());
        bothAbsent();
        dispatch();
        api.get("/api/messages?channel=WHATSAPP&status=SKIPPED", admin.accessToken())
                .andExpect(jsonPath("$.total").value(2));
        api.get("/api/messages?channel=SMS", admin.accessToken()).andExpect(jsonPath("$.total").value(0));
        api.get("/api/whatsapp/outbox", admin.accessToken()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void anAdminAsksForAPackAndTheSuperAdminSeesItInTheSchoolsList() throws Exception {
        BillingFixtures billing = new BillingFixtures(api);
        Session root = billing.root();
        api.get("/api/platform/whatsapp/balances", admin.accessToken()).andExpect(status().isForbidden());
        // A school that never changed anything shows the defaults.
        api.get("/api/platform/whatsapp/balances", root.accessToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.tenantId == '%s')].credits".formatted(school.tenantId())).value(100))
                .andExpect(jsonPath("$[?(@.tenantId == '%s')].mode".formatted(school.tenantId())).value("RAPOLUS"));

        api.post("/api/whatsapp/pack-request", admin.accessToken(), "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.packRequestedAt").isNotEmpty())
                .andExpect(jsonPath("$.lowBalance").value(50));
        api.get("/api/platform/whatsapp/balances", root.accessToken())
                .andExpect(jsonPath("$[?(@.tenantId == '%s')].packRequestedAt".formatted(school.tenantId()))
                        .isNotEmpty());

        // Adding the pack clears the request.
        api.post("/api/platform/schools/" + school.tenantId() + "/whatsapp/credits", root.accessToken(), """
                {"messages":1000}""").andExpect(status().isOk()).andExpect(jsonPath("$.packRequestedAt").isEmpty());
        api.get("/api/platform/whatsapp/balances", root.accessToken())
                .andExpect(jsonPath("$[?(@.tenantId == '%s')].credits".formatted(school.tenantId())).value(1100));
    }

    @Test
    void whatsAppMessagesGoInEnglishEvenWhenTheSchoolChoseTelugu() throws Exception {
        api.put("/api/notifications/settings", admin.accessToken(), """
                {"absenceAlertsEnabled":true,"absenceAlertChannel":"WHATSAPP_SMS","alertLanguage":"te",
                 "quietHoursEnabled":false,"quietHoursStart":"21:00","quietHoursEnd":"07:00"}""")
                .andExpect(status().isOk());
        bothAbsent();
        try (java.sql.Connection c = ownerConnection(); java.sql.PreparedStatement ps = c.prepareStatement(
                "select language, body from notifications.message where tenant_id = ? and channel = 'WHATSAPP'")) {
            ps.setObject(1, school.tenantId());
            try (java.sql.ResultSet rs = ps.executeQuery()) {
                int rows = 0;
                while (rs.next()) {
                    rows++;
                    assertThat(rs.getString("language")).isEqualTo("en");
                    assertThat(rs.getString("body")).contains("was marked absent");
                }
                assertThat(rows).isEqualTo(2);
            }
        }
    }
}
