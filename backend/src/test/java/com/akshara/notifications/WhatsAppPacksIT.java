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
 * Seeing and buying Rapolus WhatsApp messages: the school's admins are warned once when few are left and once when
 * none are, a school asks for a pack that the Super Admin confirms when paid, the Super Admin sees every school's
 * balance, and a school words its own messages for email and its own WhatsApp.
 */
class WhatsAppPacksIT extends IntegrationTest {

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
        asha = TestApi.read(api.post("/api/students", admin.accessToken(), SchoolFixtures.studentJson(section, "P-1",
                "Asha", "Rao", "Lata Rao", "9876500001", 1)).andExpect(status().isCreated()), "$.id");
        bala = TestApi.read(api.post("/api/students", admin.accessToken(), SchoolFixtures.studentJson(section, "P-2",
                "Bala", "Iyer", "Uma Iyer", "9876500002", 2)).andExpect(status().isCreated()), "$.id");
        api.put("/api/notifications/settings", admin.accessToken(), """
                {"absenceAlertsEnabled":true,"absenceAlertChannel":"WHATSAPP_SMS","alertLanguage":"en",
                 "quietHoursEnabled":false,"quietHoursStart":"21:00","quietHoursEnd":"07:00"}""")
                .andExpect(status().isOk());
    }

    private void absent(String... students) throws Exception {
        StringBuilder entries = new StringBuilder();
        for (String s : students) {
            entries.append(entries.isEmpty() ? "" : ",").append("{\"studentId\":\"%s\",\"status\":\"ABSENT\"}"
                    .formatted(s));
        }
        api.put("/api/attendance/registers/" + section + "/" + today, admin.accessToken(),
                "{\"entries\":[" + entries + "]}").andExpect(status().isOk());
    }

    private void dispatch() {
        dispatcher.dispatchSchool(school.tenantId(), java.time.Instant.now());
    }

    private void balance(int credits) throws Exception {
        api.get("/api/whatsapp", admin.accessToken()).andExpect(status().isOk());
        try (java.sql.Connection c = ownerConnection(); java.sql.PreparedStatement ps = c.prepareStatement(
                "insert into notifications.whatsapp_settings (id, tenant_id, mode, credits, created_at, updated_at) "
                        + "values (gen_random_uuid(), ?, 'RAPOLUS', ?, now(), now()) on conflict (tenant_id) do "
                        + "update set credits = excluded.credits, warned_level = 0")) {
            ps.setObject(1, school.tenantId());
            ps.setInt(2, credits);
            ps.executeUpdate();
        }
    }

    private String emails() throws Exception {
        return api.get("/api/messages?channel=EMAIL&size=100", admin.accessToken()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void theAdminsAreWarnedOnceWhenFewAreLeftAndOnceWhenNoneAre() throws Exception {
        balance(51);
        absent(asha, bala);
        dispatch();
        api.get("/api/whatsapp", admin.accessToken()).andExpect(jsonPath("$.credits").value(49));
        assertThat(emails()).contains("\"templateKey\":\"whatsapp.low\"").doesNotContain("whatsapp.empty");

    }

    @Test
    void whenTheLastMessageIsSpentTheAdminsAreToldOnce() throws Exception {
        balance(1);
        absent(asha, bala);
        dispatch();
        api.get("/api/whatsapp", admin.accessToken()).andExpect(jsonPath("$.credits").value(0));
        String mail = emails();
        assertThat(mail.split("whatsapp.empty", -1).length - 1).isEqualTo(1);
        assertThat(mail).doesNotContain("whatsapp.low");
    }

    @Test
    void aSchoolAsksForAPackAndTheSuperAdminAddsItWhenPaid() throws Exception {
        api.createUser(admin, "Teacher", "teacher@" + school.code() + ".akshara.test", List.of("TEACHER"));
        Session teacher = api.login(school.code(), "teacher@" + school.code() + ".akshara.test", TestApi.PASSWORD);
        api.post("/api/whatsapp/packs", teacher.accessToken(), null).andExpect(status().isForbidden());
        String pack = TestApi.read(api.post("/api/whatsapp/packs", admin.accessToken(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openPack.messages").value(1000))
                .andExpect(jsonPath("$.openPack.pricePaise").value(49900)), "$.openPack.id");
        api.post("/api/whatsapp/packs", admin.accessToken(), null).andExpect(status().isConflict());

        Session root = new BillingFixtures(api).root();
        api.get("/api/platform/whatsapp", admin.accessToken()).andExpect(status().isForbidden());
        String all = api.get("/api/platform/whatsapp", root.accessToken()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(all).contains(school.tenantId().toString()).contains(pack);

        String base = "/api/platform/schools/" + school.tenantId() + "/whatsapp/packs/" + pack;
        api.post(base + "/paid", admin.accessToken(), "{\"reference\":\"UPI 123\"}")
                .andExpect(status().isForbidden());
        api.post(base + "/paid", root.accessToken(), "{\"reference\":\" \"}").andExpect(status().isBadRequest());
        api.post(base + "/paid", root.accessToken(), "{\"reference\":\"UPI 123\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.credits").value(1100))
                .andExpect(jsonPath("$.openPack").doesNotExist());
        api.post(base + "/paid", root.accessToken(), "{\"reference\":\"UPI 123\"}")
                .andExpect(status().isNotFound());
        assertThat(emails()).contains("\"templateKey\":\"whatsapp.pack_added\"");

        // A new request can be withdrawn by the school.
        String second = TestApi.read(api.post("/api/whatsapp/packs", admin.accessToken(), null), "$.openPack.id");
        api.post("/api/whatsapp/packs/" + second + "/cancel", admin.accessToken(), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.openPack").doesNotExist());
        api.get("/api/whatsapp", admin.accessToken()).andExpect(jsonPath("$.credits").value(1100));
    }

    @Test
    void aSchoolWordsItsOwnMessagesForItsOwnWhatsApp() throws Exception {
        String list = api.get("/api/message-templates", admin.accessToken()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(list).contains("attendance.absence").doesNotContain("billing.").doesNotContain("password_reset");

        String url = "/api/message-templates/attendance.absence";
        api.put(url, admin.accessToken(), "{\"text\":\"Hello {guardian}, {student} is absent today.\"}")
                .andExpect(status().isBadRequest());
        api.put(url, admin.accessToken(), "{\"text\":\"Dear {guardian}, {student} ({class}) was absent at {school} "
                + "on {date}. Please call the office. - Principal {nope}\"}").andExpect(status().isBadRequest());
        api.put("/api/message-templates/billing.past_due", admin.accessToken(), "{\"text\":\"{school} pay now please\"}")
                .andExpect(status().isNotFound());
        api.put(url, admin.accessToken(), "{\"text\":\"Namaste {guardian}, {student} ({class}) did not come to "
                + "{school} on {date}. Please call the office. - Principal\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.text").value(org.hamcrest.Matchers
                        .startsWith("Namaste")));

        api.put("/api/whatsapp", admin.accessToken(), "{\"mode\":\"OWN\"}").andExpect(status().isOk());
        absent(asha, bala);
        dispatch();
        assertThat(api.get("/api/whatsapp/outbox", admin.accessToken()).andReturn().getResponse()
                .getContentAsString()).contains("Namaste Lata Rao").contains("- Principal");

        api.delete(url, admin.accessToken()).andExpect(status().isOk()).andExpect(jsonPath("$.text").doesNotExist());
    }
}
