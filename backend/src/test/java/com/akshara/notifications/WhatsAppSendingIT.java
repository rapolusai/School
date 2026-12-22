package com.akshara.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import com.akshara.support.IntegrationTest;
import com.akshara.support.SchoolFixtures;
import com.akshara.support.TestApi;
import com.akshara.support.TestApi.School;
import com.akshara.support.TestApi.Session;

/** The school's WhatsApp sending mode: Off, Own phone (the "Send from your phone" page) and Automatic. */
class WhatsAppSendingIT extends IntegrationTest {

    static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    static final String OUTBOX = "/api/messages/phone-outbox";

    @Autowired
    MessageDispatcher dispatcher;

    private final LocalDate today = LocalDate.now(INDIA);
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
        asha = TestApi.read(api.post("/api/students", admin.accessToken(), SchoolFixtures.studentJson(section, "N-1",
                "Asha", "Rao", "Lata Rao", "9876500001", 1)).andExpect(status().isCreated()), "$.id");
        bala = TestApi.read(api.post("/api/students", admin.accessToken(), SchoolFixtures.studentJson(section, "N-2",
                "Bala", "Iyer", "Uma Iyer", "+91 98765 00002", 2)).andExpect(status().isCreated()), "$.id");
    }

    @Test
    void aSchoolThatNeverChoseUsesThePlatformDefault() throws Exception {
        // The test configuration's default is Automatic; production's is Own phone.
        api.get("/api/notifications/settings", admin.accessToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.whatsAppMode").value("AUTOMATIC"))
                .andExpect(jsonPath("$.whatsAppModeChosen").value(false));
        // Saving the other settings without a mode leaves it unchosen.
        api.put("/api/notifications/settings", admin.accessToken(), settings(null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.whatsAppModeChosen").value(false));
        mode("OWN_PHONE").andExpect(jsonPath("$.whatsAppMode").value("OWN_PHONE"))
                .andExpect(jsonPath("$.whatsAppModeChosen").value(true));
        // Leaving it out later keeps the choice.
        api.put("/api/notifications/settings", admin.accessToken(), settings(null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.whatsAppMode").value("OWN_PHONE"));
        api.put("/api/notifications/settings", admin.accessToken(), settings("\"PIGEON\""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void ownPhoneModeLeavesMessagesForStaffToSendFromTheirPhone() throws Exception {
        mode("OWN_PHONE");
        mark(today, "ABSENT", "ABSENT");
        // Late at night (quiet hours) too: nothing is sent, so nothing has to wait for the morning.
        assertThat(dispatcher.dispatchSchool(school.tenantId(), at(today, 23, 0))).isEqualTo(2);

        api.get(OUTBOX + "/summary", admin.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("OWN_PHONE"))
                .andExpect(jsonPath("$.waiting").value(2));
        String id = TestApi.read(api.get(OUTBOX, admin.accessToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.byTemplate['attendance.absence']").value(2))
                .andExpect(jsonPath("$.items[0].recipientName").value("Lata Rao"))
                .andExpect(jsonPath("$.items[0].phone").value("9876500001"))
                .andExpect(jsonPath("$.items[0].body").value(startsWith("Dear Lata Rao, Asha Rao (Class 5 A) was marked absent")))
                .andExpect(jsonPath("$.items[0].waLink").value(startsWith(
                        "https://wa.me/919876500001?text=Dear%20Lata%20Rao%2C%20Asha%20Rao")))
                .andExpect(jsonPath("$.items[1].waLink").value(startsWith("https://wa.me/919876500002?text="))),
                "$.items[0].id");
        api.get("/api/messages?status=READY", admin.accessToken()).andExpect(jsonPath("$.total").value(2));

        api.post(OUTBOX + "/" + id + "/sent", admin.accessToken(), "{}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SENT"))
                .andExpect(jsonPath("$.sentByName").exists());
        api.post(OUTBOX + "/" + id + "/sent", admin.accessToken(), "{}").andExpect(status().isConflict());
        api.get("/api/messages/" + id, admin.accessToken())
                .andExpect(jsonPath("$.status").value("SENT"))
                .andExpect(jsonPath("$.sentByName").exists());
        api.get(OUTBOX + "/summary", admin.accessToken()).andExpect(jsonPath("$.waiting").value(1));

        // Bala turns up after all: the waiting alert is taken off the page, as a queued one would be.
        mark(today, "ABSENT", "PRESENT").andExpect(jsonPath("$.alertsCancelled").value(1));
        api.get(OUTBOX, admin.accessToken()).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void staffCanSkipOneOrAllWaitingMessages() throws Exception {
        mode("OWN_PHONE");
        mark(today, "ABSENT", "ABSENT");
        dispatcher.dispatchSchool(school.tenantId(), Instant.now());
        String id = TestApi.read(api.get(OUTBOX, admin.accessToken()), "$.items[0].id");
        api.post(OUTBOX + "/" + id + "/skip", admin.accessToken(), "{}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SKIPPED"));
        api.get("/api/messages/" + id, admin.accessToken())
                .andExpect(jsonPath("$.lastError").value(startsWith("Skipped on the Send from your phone page")));
        api.post(OUTBOX + "/skip-all", admin.accessToken(), "{\"templateKey\":\"fees.reminder\"}")
                .andExpect(jsonPath("$.skipped").value(0));
        api.post(OUTBOX + "/skip-all", admin.accessToken(), "{}").andExpect(jsonPath("$.skipped").value(1));
        api.get(OUTBOX + "/summary", admin.accessToken()).andExpect(jsonPath("$.waiting").value(0));
    }

    @Test
    void offModeSendsNoPhoneMessages() throws Exception {
        mode("OFF");
        mark(today, "ABSENT", "PRESENT");
        dispatcher.dispatchSchool(school.tenantId(), Instant.now());
        api.get("/api/messages", admin.accessToken())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].status").value("SKIPPED"))
                .andExpect(jsonPath("$.items[0].lastError").value(MessageDispatcher.WHATSAPP_OFF));
        api.get(OUTBOX, admin.accessToken()).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void switchingModesMovesTheWaitingMessages() throws Exception {
        mode("OWN_PHONE");
        mark(today, "ABSENT", "ABSENT");
        dispatcher.dispatchSchool(school.tenantId(), Instant.now());
        api.get(OUTBOX, admin.accessToken()).andExpect(jsonPath("$.total").value(2));

        // To Automatic: back in the queue, and the dispatcher sends (simulates) them.
        mode("AUTOMATIC");
        api.get("/api/messages?status=QUEUED", admin.accessToken()).andExpect(jsonPath("$.total").value(2));
        assertThat(dispatcher.dispatchSchool(school.tenantId(), at(today.plusDays(1), 10, 0))).isEqualTo(2);
        api.get("/api/messages?status=SIMULATED", admin.accessToken()).andExpect(jsonPath("$.total").value(2));

        // To Off from Own phone: waiting messages are skipped.
        mode("OWN_PHONE");
        mark(today.minusDays(1), "ABSENT", "PRESENT");
        dispatcher.dispatchSchool(school.tenantId(), Instant.now());
        api.get(OUTBOX, admin.accessToken()).andExpect(jsonPath("$.total").value(1));
        mode("OFF");
        api.get(OUTBOX, admin.accessToken()).andExpect(jsonPath("$.total").value(0));
        api.get("/api/messages?status=SKIPPED", admin.accessToken())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].lastError").value(NotificationSettingsService.TURNED_OFF));
    }

    @Test
    void onlyStaffWithMessagesSendSeeThePage() throws Exception {
        String email = "teacher@" + school.code() + ".akshara.test";
        api.createUser(admin, "Tara Teacher", email, List.of("TEACHER"));
        Session teacher = api.login(school.code(), email, TestApi.PASSWORD);
        api.get(OUTBOX, teacher.accessToken()).andExpect(status().isForbidden());
        api.get(OUTBOX + "/summary", teacher.accessToken()).andExpect(status().isForbidden());

        String accountantEmail = "accounts@" + school.code() + ".akshara.test";
        api.createUser(admin, "Anu Accounts", accountantEmail, List.of("ACCOUNTANT"));
        Session accountant = api.login(school.code(), accountantEmail, TestApi.PASSWORD);
        api.get(OUTBOX, accountant.accessToken()).andExpect(status().isOk());
    }

    @Test
    void theSuperAdminSeesEachSchoolsMode() throws Exception {
        Session root = api.platformLogin(PLATFORM_EMAIL, PLATFORM_PASSWORD);
        String path = "$[?(@.code == '" + school.code() + "')].whatsAppMode";
        api.get("/api/platform/tenants", root.accessToken()).andExpect(jsonPath(path).value("AUTOMATIC"));
        mode("OFF");
        api.get("/api/platform/tenants", root.accessToken()).andExpect(jsonPath(path).value("OFF"));
    }

    private ResultActions mode(String mode) throws Exception {
        return api.put("/api/notifications/settings", admin.accessToken(), settings("\"" + mode + "\""))
                .andExpect(status().isOk());
    }

    private static String settings(String modeJson) {
        return """
                {"absenceAlertsEnabled":true,"absenceAlertChannel":"WHATSAPP_SMS","alertLanguage":"en",
                 "quietHoursEnabled":true,"quietHoursStart":"21:00","quietHoursEnd":"07:00"%s}"""
                .formatted(modeJson == null ? "" : ",\"whatsAppMode\":" + modeJson);
    }

    private ResultActions mark(LocalDate date, String ashaMark, String balaMark) throws Exception {
        return api.put("/api/attendance/registers/" + section + "/" + date, admin.accessToken(), """
                {"entries":[{"studentId":"%s","status":"%s"},{"studentId":"%s","status":"%s"}]}"""
                .formatted(asha, ashaMark, bala, balaMark)).andExpect(status().isOk());
    }

    static Instant at(LocalDate day, int hour, int minute) {
        return day.atTime(hour, minute).atZone(INDIA).toInstant();
    }
}
