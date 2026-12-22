package com.akshara.notifications;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import org.hibernate.annotations.TenantId;

import com.akshara.shared.AssignedIdEntity;
import com.akshara.shared.Ids;

/** The school's WhatsApp choice and its Rapolus WhatsApp message balance. At most one per school. */
@Entity
@Table(schema = "notifications", name = "whatsapp_settings")
class WhatsAppSettings extends AssignedIdEntity {

    /** Messages every school gets free with Rapolus WhatsApp. */
    static final int FREE_MESSAGES = 100;

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private WhatsAppMode mode;

    @Column(nullable = false)
    private int credits;

    /** The low-balance warning already sent for the current balance: 0 none, 1 low, 2 none left. */
    @Column(nullable = false)
    private short warnedLevel;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected WhatsAppSettings() {
    }

    static WhatsAppSettings fresh() {
        WhatsAppSettings s = new WhatsAppSettings();
        s.id = Ids.newId();
        s.mode = WhatsAppMode.RAPOLUS;
        s.credits = FREE_MESSAGES;
        s.createdAt = Instant.now();
        s.updatedAt = s.createdAt;
        return s;
    }

    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }

    void changeMode(WhatsAppMode mode) {
        this.mode = mode;
    }

    /** Adds messages; a warning sent for a lower balance may go again once the balance falls back. */
    void addCredits(int messages) {
        this.credits = Math.addExact(credits, messages);
        this.warnedLevel = (short) Math.min(warnedLevel, WhatsAppService.level(credits));
    }

    @Override
    public UUID getId() {
        return id;
    }

    WhatsAppMode getMode() {
        return mode;
    }

    int getCredits() {
        return credits;
    }
}
