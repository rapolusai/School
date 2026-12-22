package com.akshara.notifications;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.akshara.audit.AuditService;
import com.akshara.audit.AuditService.Actor;
import com.akshara.shared.ApiException;
import com.akshara.shared.TenantContext;

/**
 * The "Send from your phone" page ({@link WhatsAppMode#OWN_PHONE}): messages the dispatcher left {@link MessageStatus#READY}
 * for a member of staff to open in WhatsApp on their own phone, then mark sent or skip. Unlike the message log it
 * shows the full number and text, since the person has to send them (messages.send).
 */
@Service
@Transactional
public class PhoneOutboxService {

    public static final int MAX_PAGE_SIZE = 100;

    /** Why a message was taken off the page by a member of staff. */
    static final String SKIPPED_BY_STAFF = "Skipped on the Send from your phone page";

    public record OutboxRow(UUID id, Instant createdAt, Channel channel, String phone, String waLink,
            String recipientName, String templateKey, String language, String body, String relatedType,
            UUID relatedId, String relatedLabel) {

        static OutboxRow of(Message m) {
            return new OutboxRow(m.getId(), m.getCreatedAt(), m.getChannel(), m.getRecipient(),
                    WaLink.link(m.getRecipient(), m.getBody()), m.getRecipientName(), m.getTemplateKey(),
                    m.getLanguage(), m.getBody(), m.getRelatedType(), m.getRelatedId(), m.getRelatedLabel());
        }
    }

    /** One page of waiting messages, with how many wait per template (for the filter chips) and the mode. */
    public record OutboxPage(List<OutboxRow> items, int page, int size, long total, Map<String, Long> byTemplate,
            WhatsAppMode mode) {
    }

    public record OutboxSummary(WhatsAppMode mode, long waiting) {
    }

    /** What became of one message. */
    public record OutboxResult(UUID id, MessageStatus status, Instant sentAt, String sentByName) {
    }

    private final MessageRepository messages;
    private final NotificationSettingsService settings;
    private final WhatsAppSending sending;
    private final AuditService audit;

    public PhoneOutboxService(MessageRepository messages, NotificationSettingsService settings,
            WhatsAppSending sending, AuditService audit) {
        this.messages = messages;
        this.settings = settings;
        this.sending = sending;
        this.audit = audit;
    }

    /** Oldest first, so the longest-waiting parent is reached first. {@code templateKey} null means every kind. */
    @Transactional(readOnly = true)
    public OutboxPage list(String templateKey, int page, int size) {
        TenantContext.require();
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        int pageNo = Math.max(page, 0);
        List<Message> all = messages.allReady();
        Map<String, Long> byTemplate = new TreeMap<>();
        all.forEach(m -> byTemplate.merge(m.getTemplateKey(), 1L, Long::sum));
        List<Message> shown = templateKey == null || templateKey.isBlank() ? all
                : all.stream().filter(m -> m.getTemplateKey().equals(templateKey)).toList();
        List<OutboxRow> items = shown.stream().skip((long) pageNo * pageSize).limit(pageSize).map(OutboxRow::of)
                .toList();
        return new OutboxPage(items, pageNo, pageSize, shown.size(), byTemplate, mode());
    }

    /** The menu badge: the mode in force and how many messages wait. */
    @Transactional(readOnly = true)
    public OutboxSummary summary() {
        TenantContext.require();
        return new OutboxSummary(mode(), messages.countByStatus(MessageStatus.READY));
    }

    /** The member of staff sent it from their phone. A message already sent or skipped answers 409. */
    public OutboxResult markSent(UUID id, Actor actor) {
        TenantContext.require();
        Message m = ready(id);
        m.sentFromPhone(actor.id(), actor.name(), Instant.now());
        messages.saveAndFlush(m);
        return new OutboxResult(m.getId(), m.getStatus(), m.getSentAt(), m.getSentByName());
    }

    public OutboxResult skip(UUID id, Actor actor) {
        TenantContext.require();
        Message m = ready(id);
        m.skip(SKIPPED_BY_STAFF + (actor.name() == null ? "" : " by " + actor.name()));
        messages.saveAndFlush(m);
        return new OutboxResult(m.getId(), m.getStatus(), null, null);
    }

    /**
     * Skips every waiting message of one kind ({@code templateKey}, or all kinds when null) queued before
     * {@code before} (or any time when null). Returns how many.
     */
    public int skipAll(String templateKey, Instant before, Actor actor) {
        TenantContext.require();
        int skipped = 0;
        for (Message m : messages.allReady()) {
            if ((templateKey == null || m.getTemplateKey().equals(templateKey))
                    && (before == null || m.getCreatedAt().isBefore(before))) {
                m.skip(SKIPPED_BY_STAFF + (actor.name() == null ? "" : " by " + actor.name()));
                skipped++;
            }
        }
        messages.flush();
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("templateKey", templateKey == null ? "all" : templateKey);
        details.put("before", before == null ? "any" : before.toString());
        details.put("skipped", skipped);
        audit.record(actor, "messages.phone_outbox_skipped", "notification_settings", TenantContext.require(),
                details);
        return skipped;
    }

    private Message ready(UUID id) {
        return messages.lockReady(id).orElseThrow(() -> messages.findById(id).isPresent()
                ? new ApiException(HttpStatus.CONFLICT, "Already handled", "This message was already sent or skipped.")
                : ApiException.notFound("Message"));
    }

    private WhatsAppMode mode() {
        return sending.modeOf(settings.current());
    }
}
