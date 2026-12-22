package com.akshara.notifications;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Sends the WHATSAPP channel through Meta's WhatsApp Cloud API ({@code akshara.notifications.whatsapp.sender=meta},
 * WHATSAPP_SENDER in the server's .env), from the Rapolus WhatsApp Business number (its phone number id and a
 * permanent access token, WHATSAPP_PHONE_NUMBER_ID and WHATSAPP_TOKEN).
 *
 * <p>Every message is sent as the Meta-approved template of the same name ({@link MetaTemplates#name}), in English,
 * with the template's placeholders as named parameters; Meta builds the text, so a school's own wording is not used
 * here. The dispatcher sends messages one by one, retries what can be retried and gives up on what cannot (a number
 * not on WhatsApp, a template Meta has not approved). Only message ids and Meta's error codes are ever logged.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
@ConditionalOnProperty(name = "akshara.notifications.whatsapp.sender", havingValue = "meta")
public class MetaWhatsAppSender implements MessageSender {

    private static final Logger log = LoggerFactory.getLogger(MetaWhatsAppSender.class);

    /** Meta error codes where trying again cannot help: the number, the template or its parameters are wrong. */
    private static final Set<Integer> PERMANENT = Set.of(100, 131008, 131009, 131021, 131026, 131051, 132000,
            132001, 132005, 132007, 132012, 132015, 132016);

    private final JsonMapper json;
    private final HttpClient http;
    private final String endpoint;
    private final String token;
    private final Duration timeout;

    @Autowired
    MetaWhatsAppSender(JsonMapper json,
            @Value("${akshara.notifications.whatsapp.token:}") String token,
            @Value("${akshara.notifications.whatsapp.phone-number-id:}") String phoneNumberId,
            @Value("${akshara.notifications.whatsapp.base-url:https://graph.facebook.com}") String baseUrl,
            @Value("${akshara.notifications.whatsapp.api-version:v21.0}") String apiVersion,
            @Value("${akshara.notifications.whatsapp.timeout:PT10S}") Duration timeout) {
        if (token == null || token.isBlank() || phoneNumberId == null || phoneNumberId.isBlank()) {
            throw new IllegalStateException("akshara.notifications.whatsapp.sender is meta but WHATSAPP_TOKEN or "
                    + "WHATSAPP_PHONE_NUMBER_ID is not set");
        }
        this.json = json;
        this.token = token.trim();
        this.timeout = timeout;
        this.endpoint = baseUrl.replaceAll("/+$", "") + "/" + apiVersion + "/" + phoneNumberId.trim() + "/messages";
        this.http = HttpClient.newBuilder().connectTimeout(timeout).build();
    }

    @Override
    public boolean supports(Channel channel) {
        return channel == Channel.WHATSAPP;
    }

    @Override
    public SendResult send(OutgoingMessage message) throws MessageSendException {
        if (!MessageTemplates.exists(message.templateKey())) {
            throw new MessageSendException("No WhatsApp template for this message", false);
        }
        List<Map<String, Object>> parameters = new ArrayList<>();
        for (Map.Entry<String, String> p : MetaTemplates.parameters(message.templateKey(), message.params())
                .entrySet()) {
            parameters.add(Map.of("type", "text", "parameter_name", p.getKey(), "text", p.getValue()));
        }
        Map<String, Object> template = new LinkedHashMap<>();
        template.put("name", MetaTemplates.name(message.templateKey()));
        template.put("language", Map.of("code", MetaTemplates.LANGUAGE));
        if (!parameters.isEmpty()) {
            template.put("components", List.of(Map.of("type", "body", "parameters", parameters)));
        }
        String ref = post(message.recipient(), template, message.id().toString());
        log.debug("WhatsApp message {} accepted by Meta", message.id());
        return SendResult.sent(ref);
    }

    /**
     * Sends Meta's own "hello_world" template (on every WhatsApp Business account, no approval needed) to check the
     * token and the number. Returns Meta's message id.
     */
    public String sendTest(String phone) throws MessageSendException {
        return post(phone, Map.of("name", "hello_world", "language", Map.of("code", "en_US")), "test");
    }

    /** Meta wants the number with its country code and no "+": a 10-digit Indian mobile gets 91 in front. */
    static String toWhatsAppNumber(String phone) throws MessageSendException {
        String digits = phone == null ? "" : phone.replaceAll("[^0-9]", "");
        if (digits.length() == 11 && digits.startsWith("0")) {
            digits = digits.substring(1);
        }
        if (digits.length() == 10) {
            digits = "91" + digits;
        }
        if (digits.length() < 11 || digits.length() > 15) {
            throw new MessageSendException("Not a valid mobile number", false);
        }
        return digits;
    }

    private String post(String phone, Map<String, Object> template, String logId) throws MessageSendException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("messaging_product", "whatsapp");
        body.put("recipient_type", "individual");
        body.put("to", toWhatsAppNumber(phone));
        body.put("type", "template");
        body.put("template", template);
        HttpRequest call = HttpRequest.newBuilder(URI.create(endpoint))
                .timeout(timeout)
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                .build();
        HttpResponse<String> response;
        try {
            response = http.send(call, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            log.warn("WhatsApp message {}: Meta could not be reached ({})", logId, e.getClass().getSimpleName());
            throw new MessageSendException("WhatsApp could not be reached", true);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MessageSendException("Sending was interrupted", true);
        }
        JsonNode reply = parse(response.body());
        if (response.statusCode() / 100 == 2) {
            String id = reply == null ? null : reply.path("messages").path(0).path("id").asString(null);
            if (id == null || id.isBlank()) {
                throw new MessageSendException("WhatsApp gave no message id", true);
            }
            return id;
        }
        int code = reply == null ? 0 : reply.path("error").path("code").asInt(0);
        log.warn("WhatsApp message {} refused by Meta: HTTP {}, error {}", logId, response.statusCode(), code);
        throw refusal(response.statusCode(), code);
    }

    private JsonNode parse(String body) {
        try {
            return body == null || body.isBlank() ? null : json.readTree(body);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** A reason the school can read in its message log (no number, no text), and whether a retry can help. */
    static MessageSendException refusal(int httpStatus, int code) {
        if (code == 131026 || code == 131021) {
            return new MessageSendException("This number is not on WhatsApp", false);
        }
        if (code == 132000 || code == 132001 || code == 132005 || code == 132007 || code == 132012
                || code == 132015 || code == 132016) {
            return new MessageSendException("Meta has not approved this message template yet (error " + code + ")",
                    false);
        }
        if (code == 190 || httpStatus == 401) {
            return new MessageSendException("WhatsApp sign-in token is invalid or expired (error " + code + ")", true);
        }
        if (code == 130429 || code == 131056 || code == 80007 || httpStatus == 429) {
            return new MessageSendException("WhatsApp is limiting messages; will retry", true);
        }
        if (PERMANENT.contains(code)) {
            return new MessageSendException("WhatsApp refused this message (error " + code + ")", false);
        }
        boolean serverSide = httpStatus >= 500 || code == 131000 || code == 131016 || code == 2 || code == 1;
        return new MessageSendException("WhatsApp refused this message (error " + (code == 0 ? httpStatus : code)
                + ")", serverSide);
    }
}
