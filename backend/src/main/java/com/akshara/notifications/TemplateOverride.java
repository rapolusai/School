package com.akshara.notifications;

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

/** The school's own English wording for one message template. */
@Entity
@Table(schema = "notifications", name = "template_override")
class TemplateOverride extends AssignedIdEntity {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false, updatable = false)
    private String templateKey;

    @Column(nullable = false)
    private String body;

    @Column(nullable = false)
    private String updatedByName;

    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected TemplateOverride() {
    }

    TemplateOverride(String templateKey, String body, String by) {
        this.id = Ids.newId();
        this.templateKey = templateKey;
        change(body, by);
    }

    void change(String body, String by) {
        this.body = body;
        this.updatedByName = by;
        this.updatedAt = Instant.now();
    }

    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }

    @Override
    public UUID getId() {
        return id;
    }

    String getTemplateKey() {
        return templateKey;
    }

    String getBody() {
        return body;
    }

    String getUpdatedByName() {
        return updatedByName;
    }

    Instant getUpdatedAt() {
        return updatedAt;
    }
}
