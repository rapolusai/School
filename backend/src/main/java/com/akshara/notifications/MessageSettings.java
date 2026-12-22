package com.akshara.notifications;

import java.time.LocalTime;

/**
 * A school's message settings: whether parents get absence alerts, on which channel and in which language, the quiet
 * hours during which messages wait in the queue until the morning, and how WhatsApp messages are sent. A null
 * {@code whatsAppMode} means the school never chose one: {@link WhatsAppSending#modeOf} gives the platform default.
 */
public record MessageSettings(boolean absenceAlertsEnabled, AlertChannel absenceAlertChannel, String alertLanguage,
        boolean quietHoursEnabled, LocalTime quietHoursStart, LocalTime quietHoursEnd, WhatsAppMode whatsAppMode) {

    public static final MessageSettings DEFAULTS = new MessageSettings(true, AlertChannel.WHATSAPP_SMS,
            MessageTemplates.ENGLISH, true, LocalTime.of(21, 0), LocalTime.of(7, 0), null);

    /** Settings that leave the WhatsApp sending mode as it is. */
    public MessageSettings(boolean absenceAlertsEnabled, AlertChannel absenceAlertChannel, String alertLanguage,
            boolean quietHoursEnabled, LocalTime quietHoursStart, LocalTime quietHoursEnd) {
        this(absenceAlertsEnabled, absenceAlertChannel, alertLanguage, quietHoursEnabled, quietHoursStart,
                quietHoursEnd, null);
    }

    public MessageSettings withWhatsAppMode(WhatsAppMode mode) {
        return new MessageSettings(absenceAlertsEnabled, absenceAlertChannel, alertLanguage, quietHoursEnabled,
                quietHoursStart, quietHoursEnd, mode);
    }
}
