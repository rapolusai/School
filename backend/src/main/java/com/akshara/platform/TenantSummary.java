package com.akshara.platform;

import java.time.Instant;
import java.util.UUID;

/**
 * A school as the Super Admin console lists it. {@code whatsAppMode} is how it sends WhatsApp messages (OFF, OWN_PHONE
 * or AUTOMATIC): its own choice or, when it never chose, the platform default.
 */
public record TenantSummary(UUID id, String name, String code, TenantStatus status, Plan plan, Board board,
        String city, Instant createdAt, Instant trialEndsAt, long userCount, String whatsAppMode) {

    static TenantSummary of(Tenant t, long userCount, String whatsAppMode) {
        return new TenantSummary(t.getId(), t.getName(), t.getCode(), t.getStatus(), t.getPlan(), t.getBoard(),
                t.getCity(), t.getCreatedAt(), t.getTrialEndsAt(), userCount, whatsAppMode);
    }
}
