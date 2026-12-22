package com.akshara.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.akshara.support.IntegrationTest;
import com.akshara.support.SchoolFixtures;
import com.akshara.support.TestApi;
import com.akshara.support.TestApi.School;
import com.akshara.support.TestApi.Session;
import com.sun.net.httpserver.HttpServer;

/**
 * Rapolus WhatsApp through Meta, end to end against a stand-in for Meta's Cloud API: a teacher saves attendance, and
 * the dispatcher sends each absent child's parent the approved template, one message per parent, one at a time; a
 * number that is not on WhatsApp fails at once and continues as an SMS.
 */
class MetaWhatsAppIT extends IntegrationTest {

    private static final List<String> REQUESTS = new CopyOnWriteArrayList<>();
    private static final AtomicInteger IDS = new AtomicInteger();
    private static final HttpServer META = startMeta();

    @Autowired
    MessageDispatcher dispatcher;

    private static HttpServer startMeta() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                REQUESTS.add(body);
                boolean notOnWhatsApp = body.contains("\"919876500002\"");
                String reply = notOnWhatsApp ? "{\"error\":{\"code\":131026,\"message\":\"undeliverable\"}}"
                        : "{\"messages\":[{\"id\":\"wamid.IT" + IDS.incrementAndGet() + "\"}]}";
                byte[] out = reply.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(notOnWhatsApp ? 400 : 200, out.length);
                exchange.getResponseBody().write(out);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void meta(DynamicPropertyRegistry registry) {
        registry.add("akshara.notifications.whatsapp.sender", () -> "meta");
        registry.add("akshara.notifications.whatsapp.token", () -> "it-token");
        registry.add("akshara.notifications.whatsapp.phone-number-id", () -> "100200300");
        registry.add("akshara.notifications.whatsapp.base-url",
                () -> "http://127.0.0.1:" + META.getAddress().getPort());
    }

    @AfterAll
    static void stopMeta() {
        META.stop(0);
    }

    @Test
    void attendanceSendsEachAbsentChildsParentTheApprovedTemplateOneByOne() throws Exception {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        School school = api.signup();
        Session admin = api.login(school);
        SchoolFixtures fixtures = new SchoolFixtures(api);
        fixtures.year(admin, "This year", today.minusDays(100).toString(), today.plusDays(200).toString(), true);
        String section = fixtures.section(admin, fixtures.schoolClass(admin, "Class 5"), "A", null);
        String asha = TestApi.read(api.post("/api/students", admin.accessToken(), SchoolFixtures.studentJson(section,
                "M-1", "Asha", "Rao", "Lata Rao", "9876500001", 1)).andExpect(status().isCreated()), "$.id");
        String bala = TestApi.read(api.post("/api/students", admin.accessToken(), SchoolFixtures.studentJson(section,
                "M-2", "Bala", "Iyer", "Uma Iyer", "9876500002", 2)).andExpect(status().isCreated()), "$.id");
        String chitra = TestApi.read(api.post("/api/students", admin.accessToken(), SchoolFixtures.studentJson(
                section, "M-3", "Chitra", "Das", "Ravi Das", "9876500003", 3)).andExpect(status().isCreated()), "$.id");
        api.put("/api/notifications/settings", admin.accessToken(), """
                {"absenceAlertsEnabled":true,"absenceAlertChannel":"WHATSAPP_SMS","alertLanguage":"en",
                 "quietHoursEnabled":false,"quietHoursStart":"21:00","quietHoursEnd":"07:00"}""")
                .andExpect(status().isOk());
        api.get("/api/whatsapp", admin.accessToken()).andExpect(jsonPath("$.mode").value("RAPOLUS"))
                .andExpect(jsonPath("$.credits").value(100)).andExpect(jsonPath("$.sendingLive").value(true));
        int before = REQUESTS.size();

        // Asha and Bala are absent, Chitra is present: two parents get a message, nobody taps anything.
        api.put("/api/attendance/registers/" + section + "/" + today, admin.accessToken(), """
                {"entries":[{"studentId":"%s","status":"ABSENT"},{"studentId":"%s","status":"ABSENT"},
                            {"studentId":"%s","status":"PRESENT"}]}""".formatted(asha, bala, chitra))
                .andExpect(status().isOk()).andExpect(jsonPath("$.alertsQueued").value(2));
        dispatcher.dispatchSchool(school.tenantId(), Instant.now());

        List<String> sent = REQUESTS.subList(before, REQUESTS.size());
        assertThat(sent).hasSize(2);
        assertThat(sent).allSatisfy(body -> assertThat(body)
                .contains("\"name\":\"attendance_absence\"", "\"code\":\"en\"", "\"parameter_name\":\"guardian\""));
        assertThat(String.join("\n", sent)).contains("\"919876500001\"", "Lata Rao", "Asha Rao")
                .doesNotContain("9876500003");

        // Lata Rao's message reached WhatsApp; Uma Iyer's number is not on WhatsApp, so hers continues as an SMS.
        api.get("/api/messages?channel=WHATSAPP&status=SENT", admin.accessToken())
                .andExpect(jsonPath("$.total").value(1));
        String failed = api.get("/api/messages?channel=WHATSAPP&status=FAILED", admin.accessToken())
                .andExpect(jsonPath("$.total").value(1)).andReturn().getResponse().getContentAsString();
        assertThat(failed).contains("This number is not on WhatsApp");
        api.get("/api/messages?channel=SMS", admin.accessToken()).andExpect(jsonPath("$.total").value(1));
        api.get("/api/whatsapp", admin.accessToken()).andExpect(jsonPath("$.credits").value(98));

        // A second round sends nothing again.
        dispatcher.dispatchSchool(school.tenantId(), Instant.now());
        assertThat(REQUESTS.size() - before).isEqualTo(2);
    }
}
