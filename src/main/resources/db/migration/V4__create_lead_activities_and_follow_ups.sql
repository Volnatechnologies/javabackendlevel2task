-- Allow composite tenant-scoped foreign keys referencing leads
ALTER TABLE leads
    ADD CONSTRAINT uq_leads_tenant_id_id UNIQUE (tenant_id, id);

-- Immutable lead interaction history
CREATE TABLE lead_activities (
                                 id            UUID PRIMARY KEY,
                                 tenant_id     UUID         NOT NULL REFERENCES tenants (id),
                                 lead_id       UUID         NOT NULL,
                                 activity_type VARCHAR(20)  NOT NULL,
                                 summary       VARCHAR(255) NOT NULL,
                                 details       TEXT,
                                 occurred_at   TIMESTAMPTZ  NOT NULL,
                                 created_by    UUID         NOT NULL,
                                 created_at    TIMESTAMPTZ  NOT NULL,

                                 CONSTRAINT chk_lead_activities_type
                                     CHECK (activity_type IN ('CALL', 'EMAIL', 'MEETING', 'NOTE', 'OTHER')),
                                 CONSTRAINT fk_lead_activities_lead
                                     FOREIGN KEY (tenant_id, lead_id) REFERENCES leads (tenant_id, id),
                                 CONSTRAINT fk_lead_activities_created_by
                                     FOREIGN KEY (tenant_id, created_by) REFERENCES users (tenant_id, id)
);

CREATE INDEX idx_lead_activities_tenant_lead_occurred
    ON lead_activities (tenant_id, lead_id, occurred_at DESC, id DESC);

-- Actionable lead follow-ups and reminders
CREATE TABLE lead_follow_ups (
                                 id           UUID PRIMARY KEY,
                                 tenant_id    UUID         NOT NULL REFERENCES tenants (id),
                                 lead_id      UUID         NOT NULL,
                                 title        VARCHAR(255) NOT NULL,
                                 description  TEXT,
                                 due_at       TIMESTAMPTZ  NOT NULL,
                                 priority     VARCHAR(20)  NOT NULL,
                                 status       VARCHAR(20)  NOT NULL,
                                 assigned_to  UUID,
                                 created_by   UUID         NOT NULL,
                                 completed_by UUID,
                                 cancelled_by UUID,
                                 completed_at TIMESTAMPTZ,
                                 cancelled_at TIMESTAMPTZ,
                                 created_at   TIMESTAMPTZ  NOT NULL,
                                 updated_at   TIMESTAMPTZ  NOT NULL,
                                 version      BIGINT       NOT NULL DEFAULT 0,

                                 CONSTRAINT chk_lead_follow_ups_priority
                                     CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH')),
                                 CONSTRAINT chk_lead_follow_ups_status
                                     CHECK (status IN ('PENDING', 'COMPLETED', 'CANCELLED')),
                                 CONSTRAINT fk_lead_follow_ups_lead
                                     FOREIGN KEY (tenant_id, lead_id) REFERENCES leads (tenant_id, id),
                                 CONSTRAINT fk_lead_follow_ups_assigned_to
                                     FOREIGN KEY (tenant_id, assigned_to) REFERENCES users (tenant_id, id),
                                 CONSTRAINT fk_lead_follow_ups_created_by
                                     FOREIGN KEY (tenant_id, created_by) REFERENCES users (tenant_id, id),
                                 CONSTRAINT fk_lead_follow_ups_completed_by
                                     FOREIGN KEY (tenant_id, completed_by) REFERENCES users (tenant_id, id),
                                 CONSTRAINT fk_lead_follow_ups_cancelled_by
                                     FOREIGN KEY (tenant_id, cancelled_by) REFERENCES users (tenant_id, id)
);

CREATE INDEX idx_lead_follow_ups_tenant_status_due
    ON lead_follow_ups (tenant_id, status, due_at ASC, id ASC);

CREATE INDEX idx_lead_follow_ups_tenant_assignee_status_due
    ON lead_follow_ups (tenant_id, assigned_to, status, due_at ASC, id ASC);

CREATE INDEX idx_lead_follow_ups_tenant_lead_due
    ON lead_follow_ups (tenant_id, lead_id, due_at ASC, id ASC);