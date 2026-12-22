package com.akshara.fees;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import org.hibernate.annotations.TenantId;

import com.akshara.shared.AssignedIdEntity;
import com.akshara.shared.Ids;

/** Where parents pay the school directly: its own UPI ID and bank account. At most one per school. */
@Entity
@Table(schema = "fees", name = "payment_settings")
class PaymentSettings extends AssignedIdEntity {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    private String upiId;
    private String upiName;
    private String bankAccountName;
    private String bankName;
    private String bankAccountNumber;
    private String bankIfsc;
    private String note;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected PaymentSettings() {
    }

    static PaymentSettings create() {
        PaymentSettings s = new PaymentSettings();
        s.id = Ids.newId();
        s.createdAt = Instant.now();
        s.updatedAt = s.createdAt;
        return s;
    }


    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }

    void apply(String upiId, String upiName, String bankAccountName, String bankName, String bankAccountNumber,
            String bankIfsc, String note) {
        this.upiId = upiId;
        this.upiName = upiName;
        this.bankAccountName = bankAccountName;
        this.bankName = bankName;
        this.bankAccountNumber = bankAccountNumber;
        this.bankIfsc = bankIfsc;
        this.note = note;
    }

    @Override
    public UUID getId() {
        return id;
    }

    String getUpiId() {
        return upiId;
    }

    String getUpiName() {
        return upiName;
    }

    String getBankAccountName() {
        return bankAccountName;
    }

    String getBankName() {
        return bankName;
    }

    String getBankAccountNumber() {
        return bankAccountNumber;
    }

    String getBankIfsc() {
        return bankIfsc;
    }

    String getNote() {
        return note;
    }
}
