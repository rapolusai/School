package com.akshara.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The WhatsApp Cloud API sender against a stand-in for Meta on localhost: what it sends and how it reads refusals. */
class MetaWhatsAppSenderTest {

    private final JsonMapper json = JsonMapper.builder().build();
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private final AtomicReference<String> lastAuth = new AtomicReference<>();
    private final AtomicReference<String> lastPath = new AtomicReference<>();
    private HttpServer meta;
    private volatile int status = 200;
    private volatile String reply = "{\"messages\":[{\"id\":\"wamid.TEST123\"}]}";

    @BeforeEach
    void startMeta() throws IOException {
        meta = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        meta.createContext("/", exchange -> {
            lastPath.set(exchange.getRequestURI().getPath());
            lastAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] out = reply.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, out.length);
            exchange.getResponseBody().write(out);
            exchange.close();
        });
        meta.start();
    }

    @AfterEach
    void stopMeta() {
        meta.stop(0);
    }

    private MetaWhatsAppSender sender() {
        return new MetaWhatsAppSender(json, "test-token", "1234567890",
                "http://127.0.0.1:" + meta.getAddress().getPort(), "v21.0", Duration.ofSeconds(5));
    }

    private static MessageSender.OutgoingMessage absence(String phone) {
        return new MessageSender.OutgoingMessage(UUID.randomUUID(), UUID.randomUUID(), Channel.WHATSAPP, phone,
                MessageTemplates.ABSENCE_ALERT, "en",
                Map.of("guardian", "Anitha Sharma", "student", "Arjun Sharma", "class", "Class 5 A",
                        "school", "Rapolus Demo School", "date", "2026-12-23"),
                "rendered text is not sent");
    }

    @Test
    void sendsTheApprovedTemplateWithNamedValuesToTheNumberWithItsCountryCode() throws Exception {
        MessageSender.SendResult result = sender().send(absence("99636 59143"));

        assertThat(result.status()).isEqualTo(MessageStatus.SENT);
        assertThat(result.providerRef()).isEqualTo("wamid.TEST123");
        assertThat(lastPath.get()).isEqualTo("/v21.0/1234567890/messages");
        assertThat(lastAuth.get()).isEqualTo("Bearer test-token");
        JsonNode body = json.readTree(lastBody.get());
        assertThat(body.path("messaging_product").asString()).isEqualTo("whatsapp");
        assertThat(body.path("to").asString()).isEqualTo("919963659143");
        assertThat(body.path("type").asString()).isEqualTo("template");
        JsonNode template = body.path("template");
        assertThat(template.path("name").asString()).isEqualTo("attendance_absence");
        assertThat(template.path("language").path("code").asString()).isEqualTo("en");
        JsonNode params = template.path("components").path(0).path("parameters");
        assertThat(params.path(0).path("parameter_name").asString()).isEqualTo("guardian");
        assertThat(params.path(0).path("text").asString()).isEqualTo("Anitha Sharma");
        boolean dateWrittenOut = false;
        for (JsonNode p : params) {
            if ("date".equals(p.path("parameter_name").asString())) {
                dateWrittenOut = "23 Dec 2026".equals(p.path("text").asString());
            }
        }
        assertThat(dateWrittenOut).isTrue();
        assertThat(lastBody.get()).doesNotContain("rendered text is not sent");
    }

    @Test
    void aNumberNotOnWhatsAppFailsAtOnceAndSaysSoWithoutTheNumber() {
        status = 400;
        reply = "{\"error\":{\"code\":131026,\"message\":\"Message undeliverable 919963659143\"}}";

        assertThatThrownBy(() -> sender().send(absence("9963659143")))
                .isInstanceOfSatisfying(MessageSendException.class, e -> {
                    assertThat(e.retryable()).isFalse();
                    assertThat(e.getMessage()).isEqualTo("This number is not on WhatsApp").doesNotContain("9963");
                });
    }

    @Test
    void aTemplateMetaHasNotApprovedFailsAtOnce() {
        status = 404;
        reply = "{\"error\":{\"code\":132001}}";

        assertThatThrownBy(() -> sender().send(absence("9963659143")))
                .isInstanceOfSatisfying(MessageSendException.class, e -> {
                    assertThat(e.retryable()).isFalse();
                    assertThat(e.getMessage()).contains("not approved");
                });
    }

    @Test
    void metaBeingDownBusyOrTheTokenExpiredIsRetried() {
        for (var c : new Object[][] { { 500, "{}" }, { 429, "{\"error\":{\"code\":130429}}" },
                { 401, "{\"error\":{\"code\":190}}" } }) {
            status = (int) c[0];
            reply = (String) c[1];
            assertThatThrownBy(() -> sender().send(absence("9963659143")))
                    .isInstanceOfSatisfying(MessageSendException.class, e -> assertThat(e.retryable()).isTrue());
        }
    }

    @Test
    void metaUnreachableIsRetried() {
        MetaWhatsAppSender nowhere = new MetaWhatsAppSender(json, "t", "1", "http://127.0.0.1:1", "v21.0",
                Duration.ofSeconds(2));
        assertThatThrownBy(() -> nowhere.send(absence("9963659143")))
                .isInstanceOfSatisfying(MessageSendException.class, e -> assertThat(e.retryable()).isTrue());
    }

    @Test
    void theConnectionTestSendsMetasHelloWorld() throws Exception {
        assertThat(sender().sendTest("+91 99636 59143")).isEqualTo("wamid.TEST123");
        JsonNode template = json.readTree(lastBody.get()).path("template");
        assertThat(template.path("name").asString()).isEqualTo("hello_world");
        assertThat(template.path("language").path("code").asString()).isEqualTo("en_US");
    }

    @Test
    void numbersAreWrittenTheWayMetaWantsThem() throws Exception {
        assertThat(MetaWhatsAppSender.toWhatsAppNumber("9963659143")).isEqualTo("919963659143");
        assertThat(MetaWhatsAppSender.toWhatsAppNumber("09963659143")).isEqualTo("919963659143");
        assertThat(MetaWhatsAppSender.toWhatsAppNumber("+91 99636-59143")).isEqualTo("919963659143");
        assertThat(MetaWhatsAppSender.toWhatsAppNumber("+14155550123")).isEqualTo("14155550123");
        assertThatThrownBy(() -> MetaWhatsAppSender.toWhatsAppNumber("12345"))
                .isInstanceOfSatisfying(MessageSendException.class, e -> assertThat(e.retryable()).isFalse());
    }

    @Test
    void itWillNotStartWithoutATokenAndANumber() {
        assertThatThrownBy(() -> new MetaWhatsAppSender(json, "", "1", "http://x", "v21.0", Duration.ofSeconds(1)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("WHATSAPP_TOKEN");
    }

    @Test
    void onlyWhatsAppGoesThroughMeta() {
        assertThat(sender().supports(Channel.WHATSAPP)).isTrue();
        assertThat(sender().supports(Channel.EMAIL)).isFalse();
        assertThat(sender().supports(Channel.SMS)).isFalse();
    }
}
