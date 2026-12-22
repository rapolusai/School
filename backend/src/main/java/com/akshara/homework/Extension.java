package com.akshara.homework;

import java.time.Instant;
import java.time.LocalDate;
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

/** A later due date for one student on one homework. */
@Entity
@Table(schema = "homework", name = "extension")
class Extension extends AssignedIdEntity {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false, updatable = false)
    private UUID homeworkId;

    @Column(nullable = false, updatable = false)
    private UUID studentId;

    @Column(nullable = false)
    private LocalDate dueOn;

    private String reason;

    @Column(nullable = false)
    private String setByName;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected Extension() {
    }

    Extension(UUID homeworkId, UUID studentId) {
        this.id = Ids.newId();
        this.homeworkId = homeworkId;
        this.studentId = studentId;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    void set(LocalDate dueOn, String reason, String by) {
        this.dueOn = dueOn;
        this.reason = reason;
        this.setByName = by;
    }

    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }

    @Override
    public UUID getId() {
        return id;
    }

    UUID getHomeworkId() {
        return homeworkId;
    }

    UUID getStudentId() {
        return studentId;
    }

    LocalDate getDueOn() {
        return dueOn;
    }

    String getReason() {
        return reason;
    }
}
