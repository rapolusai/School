package com.akshara.notifications;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.akshara.audit.AuditService;
import com.akshara.audit.AuditService.Actor;
import com.akshara.shared.ApiException;
import com.akshara.shared.TenantContext;

/** Reads and changes the current school's message settings. */
@Service
@Transactional
public class NotificationSettingsService {

    /** Why waiting messages were dropped when the school turned WhatsApp off. */
    static final String TURNED_OFF = "Not sent: WhatsApp was turned off for this school";

    private final NotificationSettingsRepository settings;
    private final AuditService audit;
    private final WhatsAppSending sending;
    private final MessageRepository messages;

    public NotificationSettingsService(NotificationSettingsRepository settings, AuditService audit,
            WhatsAppSending sending, MessageRepository messages) {
        this.settings = settings;
        this.audit = audit;
        this.sending = sending;
        this.messages = messages;
    }

    /** The WhatsApp sending mode in force for the current school (its choice, or the platform default). */
    @Transactional(readOnly = true)
    public WhatsAppMode whatsAppMode() {
        return sending.modeOf(current());
    }

    /** The school's settings, or the defaults when it never changed them. */
    @Transactional(readOnly = true)
    public MessageSettings current() {
        TenantContext.require();
        return settings.findCurrent().map(NotificationSettings::values).orElse(MessageSettings.DEFAULTS);
    }

    public MessageSettings update(MessageSettings values, Actor actor) {
        TenantContext.require();
        if (values.alertLanguage() == null || !MessageTemplates.LANGUAGES.contains(values.alertLanguage())) {
            throw ApiException.badRequest("Choose English, Hindi or Telugu.", "alertLanguage");
        }
        if (values.quietHoursEnabled() && values.quietHoursStart().equals(values.quietHoursEnd())) {
            throw ApiException.badRequest("Quiet hours must end at a different time than they start.",
                    "quietHoursEnd");
        }
        NotificationSettings row = settings.findCurrent().orElse(null);
        WhatsAppMode before = sending.modeOf(row == null ? null : row.values());
        if (row == null) {
            settings.saveAndFlush(new NotificationSettings(values));
        } else {
            row.apply(values);
            settings.saveAndFlush(row);
        }
        MessageSettings saved = settings.findCurrent().map(NotificationSettings::values).orElse(values);
        WhatsAppMode after = sending.modeOf(saved);
        int moved = after == before ? 0 : moveWaiting(after);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("absenceAlertsEnabled", values.absenceAlertsEnabled());
        details.put("absenceAlertChannel", values.absenceAlertChannel().name());
        details.put("alertLanguage", values.alertLanguage());
        details.put("quietHours", values.quietHoursEnabled()
                ? values.quietHoursStart() + "-" + values.quietHoursEnd() : "off");
        details.put("whatsAppMode", after.name());
        if (after != before) {
            details.put("whatsAppModeBefore", before.name());
            details.put("waitingMessagesMoved", moved);
        }
        if (actor == null) {
            audit.record("notification_settings.updated", "notification_settings", TenantContext.require(), details);
        } else {
            audit.record(actor, "notification_settings.updated", "notification_settings", TenantContext.require(),
                    details);
        }
        return saved;
    }

    /**
     * Messages waiting on the "Send from your phone" page when the mode changes: to Automatic they go back to the
     * queue to be sent; to Off they are skipped, except one-time codes. Back to Own phone nothing moves.
     */
    private int moveWaiting(WhatsAppMode now) {
        if (now == WhatsAppMode.OWN_PHONE) {
            return 0;
        }
        Instant at = Instant.now();
        int moved = 0;
        for (Message m : messages.allReady()) {
            if (now == WhatsAppMode.AUTOMATIC) {
                m.backToQueue(at);
                moved++;
            } else if (!MessageTemplates.isPhoneCode(m.getTemplateKey())) {
                m.skip(TURNED_OFF);
                moved++;
            }
        }
        messages.flush();
        return moved;
    }
}
