package com.volna.crm.activity.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "lead_activities")
public class LeadActivity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "lead_id", nullable = false, updatable = false)
    private UUID leadId;

    @Enumerated(EnumType.STRING)
    @Column(name = "activity_type", nullable = false, length = 20, updatable = false)
    private ActivityType activityType;

    @Column(name = "summary", nullable = false, length = 255, updatable = false)
    private String summary;

    @Column(name = "details", columnDefinition = "TEXT", updatable = false)
    private String details;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LeadActivity() {
    }

    public LeadActivity(
            UUID id,
            UUID tenantId,
            UUID leadId,
            ActivityType activityType,
            String summary,
            String details,
            Instant occurredAt,
            UUID createdBy,
            Instant createdAt
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.leadId = leadId;
        this.activityType = activityType;
        this.summary = summary;
        this.details = details;
        this.occurredAt = occurredAt;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getLeadId() {
        return leadId;
    }

    public ActivityType getActivityType() {
        return activityType;
    }

    public String getSummary() {
        return summary;
    }

    public String getDetails() {
        return details;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}