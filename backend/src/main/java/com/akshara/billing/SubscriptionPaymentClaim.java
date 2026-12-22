package com.akshara.billing;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import org.hibernate.annotations.TenantId;

import com.akshara.audit.AuditService.Actor;
import com.akshara.shared.AssignedIdEntity;
import com.akshara.shared.Ids;

/**
 * A school's "I have paid" for a Rapolus invoice: money sent by UPI or bank transfer straight to Rapolus's account,
 * with the UTR / UPI reference. The Super Admin confirms it (which records the payment on the invoice) or turns it
 * down with a reason.
 */
@Entity
@Table(schema = "billing", name = "payment_claim")
class SubscriptionPaymentClaim extends AssignedIdEntity {

    enum Status {
        PENDING, CONFIRMED, REJECTED
    }

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false, updatable = false)
    private UUID invoiceId;

    @Column(nullable = false, updatable = false)
    private long amountPaise;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private PaymentMode mode;

    @Column(nullable = false, updatable = false)
    private String reference;

    @Column(nullable = false, updatable = false)
    private LocalDate paidOn;

    @Column(updatable = false)
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    @Column(updatable = false)
    private UUID claimedBy;

    @Column(nullable = false, updatable = false)
    private String claimedByName;

    @Column(nullable = false, updatable = false)
    private Instant claimedAt;

    private String decidedByName;
    private Instant decidedAt;
    private String rejectReason;

    @Version
    private long version;

    protected SubscriptionPaymentClaim() {
    }

    SubscriptionPaymentClaim(UUID invoiceId, long amountPaise, PaymentMode mode, String reference, LocalDate paidOn,
            String note, Actor by) {
        this.id = Ids.newId();
        this.invoiceId = invoiceId;
        this.amountPaise = amountPaise;
        this.mode = mode;
        this.reference = reference;
        this.paidOn = paidOn;
        this.note = note;
        this.status = Status.PENDING;
        this.claimedBy = by.id();
        this.claimedByName = by.name();
        this.claimedAt = Instant.now();
    }

    void confirm(Actor by) {
        this.status = Status.CONFIRMED;
        this.decidedByName = by.name();
        this.decidedAt = Instant.now();
    }

    void reject(String reason, Actor by) {
        this.status = Status.REJECTED;
        this.rejectReason = reason;
        this.decidedByName = by.name();
        this.decidedAt = Instant.now();
    }

    @Override
    public UUID getId() {
        return id;
    }

    UUID getInvoiceId() {
        return invoiceId;
    }

    long getAmountPaise() {
        return amountPaise;
    }

    PaymentMode getMode() {
        return mode;
    }

    String getReference() {
        return reference;
    }

    LocalDate getPaidOn() {
        return paidOn;
    }

    String getNote() {
        return note;
    }

    Status getStatus() {
        return status;
    }

    String getClaimedByName() {
        return claimedByName;
    }

    Instant getClaimedAt() {
        return claimedAt;
    }

    String getDecidedByName() {
        return decidedByName;
    }

    Instant getDecidedAt() {
        return decidedAt;
    }

    String getRejectReason() {
        return rejectReason;
    }
}
