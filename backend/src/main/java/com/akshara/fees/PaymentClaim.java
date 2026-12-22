package com.akshara.fees;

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
 * A parent's "I have paid": fees sent by UPI or bank transfer straight to the school's own account, with the payment
 * reference. The school confirms it (which issues the receipt) or turns it down with a reason.
 */
@Entity
@Table(schema = "fees", name = "payment_claim")
class PaymentClaim extends AssignedIdEntity {

    enum Status {
        PENDING, CONFIRMED, REJECTED
    }

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false, updatable = false)
    private UUID studentId;

    @Column(nullable = false, updatable = false)
    private long amountPaise;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private PaymentMode mode;

    @Column(nullable = false, updatable = false)
    private String reference;

    @Column(nullable = false, updatable = false)
    private LocalDate paidOn;

    private String note;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    private UUID claimedBy;
    private String claimedByName;

    @Column(nullable = false, updatable = false)
    private Instant claimedAt;

    private UUID decidedBy;
    private String decidedByName;
    private Instant decidedAt;
    private String rejectReason;
    private UUID receiptId;

    @Version
    private long version;

    protected PaymentClaim() {
    }

    PaymentClaim(UUID studentId, long amountPaise, PaymentMode mode, String reference, LocalDate paidOn, String note,
            Actor by) {
        this.id = Ids.newId();
        this.studentId = studentId;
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

    void confirm(UUID receiptId, Actor by) {
        this.status = Status.CONFIRMED;
        this.receiptId = receiptId;
        decided(by);
    }

    void reject(String reason, Actor by) {
        this.status = Status.REJECTED;
        this.rejectReason = reason;
        decided(by);
    }

    private void decided(Actor by) {
        this.decidedBy = by.id();
        this.decidedByName = by.name();
        this.decidedAt = Instant.now();
    }

    @Override
    public UUID getId() {
        return id;
    }

    UUID getStudentId() {
        return studentId;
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

    UUID getReceiptId() {
        return receiptId;
    }
}
