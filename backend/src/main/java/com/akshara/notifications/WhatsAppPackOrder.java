package com.akshara.notifications;

import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.TenantId;
import com.akshara.shared.AssignedIdEntity;
import com.akshara.shared.Ids;

/**
 * A school asked to buy a pack of Rapolus WhatsApp messages. It pays Rapolus; the Super Admin marks it paid with the
 * payment reference and the messages are added. At most one open request per school.
 */
@Entity
@Table(schema = "notifications", name = "whatsapp_pack_order")
class WhatsAppPackOrder extends AssignedIdEntity {

    static final String REQUESTED = "REQUESTED";
    static final String PAID = "PAID";
    static final String CANCELLED = "CANCELLED";

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false, updatable = false)
    private int messages;

    @Column(nullable = false, updatable = false)
    private long pricePaise;

    @Column(nullable = false)
    private String status;

    @Column(nullable = false, updatable = false)
    private String requestedByName;

    @Column(nullable = false, updatable = false)
    private Instant requestedAt;

    private String decidedByName;

    private Instant decidedAt;

    private String reference;

    @Version
    private long version;

    protected WhatsAppPackOrder() {
    }

    WhatsAppPackOrder(int messages, long pricePaise, String requestedByName) {
        this.id = Ids.newId();
        this.messages = messages;
        this.pricePaise = pricePaise;
        this.status = REQUESTED;
        this.requestedByName = requestedByName;
        this.requestedAt = Instant.now();
    }

    boolean isOpen() {
        return REQUESTED.equals(status);
    }

    void paid(String reference, String by) {
        this.status = PAID;
        this.reference = reference;
        this.decidedByName = by;
        this.decidedAt = Instant.now();
    }

    void cancel(String by) {
        this.status = CANCELLED;
        this.decidedByName = by;
        this.decidedAt = Instant.now();
    }

    @Override
    public UUID getId() {
        return id;
    }

    int getMessages() {
        return messages;
    }

    long getPricePaise() {
        return pricePaise;
    }

    String getStatus() {
        return status;
    }

    String getRequestedByName() {
        return requestedByName;
    }

    Instant getRequestedAt() {
        return requestedAt;
    }
}
