package com.volna.crm.activity.dto;

import com.volna.crm.activity.entity.ActivityType;
import com.volna.crm.activity.entity.LeadActivity;
import com.volna.crm.common.UserSummaryResponse;

import java.time.Instant;
import java.util.UUID;

public record LeadActivityResponse(
        UUID id,
        UUID leadId,
        ActivityType activityType,
        String summary,
        String details,
        Instant occurredAt,
        UserSummaryResponse createdBy,
        Instant createdAt
) {
    public static LeadActivityResponse from(LeadActivity activity, UserSummaryResponse actor) {
        return new LeadActivityResponse(
                activity.getId(),
                activity.getLeadId(),
                activity.getActivityType(),
                activity.getSummary(),
                activity.getDetails(),
                activity.getOccurredAt(),
                actor,
                activity.getCreatedAt()
        );
    }
}