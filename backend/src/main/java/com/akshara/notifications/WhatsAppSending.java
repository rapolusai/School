package com.akshara.notifications;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The WhatsApp sending mode in force for a school: its own choice, or {@code akshara.notifications.whatsapp-default-mode}
 * (Own phone unless configured) when it never chose one.
 */
@Component
public class WhatsAppSending {

    private final WhatsAppMode defaultMode;

    public WhatsAppSending(
            @Value("${akshara.notifications.whatsapp-default-mode:OWN_PHONE}") WhatsAppMode defaultMode) {
        this.defaultMode = defaultMode;
    }

    public WhatsAppMode modeOf(MessageSettings settings) {
        return settings == null || settings.whatsAppMode() == null ? defaultMode : settings.whatsAppMode();
    }

    public WhatsAppMode defaultMode() {
        return defaultMode;
    }

    /** Messages that go to a phone number (and so follow the WhatsApp sending mode). */
    static boolean isPhone(Channel channel) {
        return channel == Channel.WHATSAPP || channel == Channel.SMS;
    }
}
