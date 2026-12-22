package com.akshara.notifications;

import java.util.UUID;

/** Rapolus confirmed the school's payment for a pack and added its messages. */
public record WhatsAppPackAdded(UUID tenantId, UUID packId, int messages, String reference, int balance) {
}
