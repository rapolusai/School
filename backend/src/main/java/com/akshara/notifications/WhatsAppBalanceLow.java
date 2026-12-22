package com.akshara.notifications;

import java.util.UUID;

/** The school's Rapolus WhatsApp balance fell under {@link WhatsAppService#LOW_BALANCE}, or ({@code empty}) to 0. */
public record WhatsAppBalanceLow(UUID tenantId, int credits, boolean empty, int packMessages, long packPricePaise) {
}
