package com.volna.crm.followup.dto;

import com.volna.crm.common.UserSummaryResponse;
import com.volna.crm.followup.entity.FollowUpPriority;
import com.volna.crm.followup.entity.FollowUpStatus;
import com.volna.crm.followup.entity.LeadFollowUp;

import java.time.Instant;
import java.util.UUID;

public record LeadFollowUpResponse(
        UUID id,
        UUID leadId,
        LeadSummaryResponse lead,
        String title,
        String description,
        Instant dueAt,
        FollowUpPriority priority,
        FollowUpStatus status,
        boolean overdue,
        UserSummaryResponse assignedTo,
        UserSummaryResponse createdBy,
        UserSummaryResponse completedBy,
        UserSummaryResponse cancelledBy,
        Instant completedAt,
        Instant cancelledAt,
        Instant createdAt,
        Instant updatedAt,
        Long version
) {
    public static LeadFollowUpResponse from(
            LeadFollowUp followUp,
            LeadSummaryResponse lead,
            UserSummaryResponse assignedTo,
            UserSummaryResponse createdBy,
            UserSummaryResponse completedBy,
            UserSummaryResponse cancelledBy,
            Instant now
    ) {
        boolean isOverdue = followUp.getStatus() == FollowUpStatus.PENDING
                && followUp.getDueAt().isBefore(now);

        return new LeadFollowUpResponse(
                followUp.getId(),
                followUp.getLeadId(),
                lead,
                followUp.getTitle(),
                followUp.getDescription(),
                followUp.getDueAt(),
                followUp.getPriority(),
                followUp.getStatus(),
                isOverdue,
                assignedTo,
                createdBy,
                completedBy,
                cancelledBy,
                followUp.getCompletedAt(),
                followUp.getCancelledAt(),
                followUp.getCreatedAt(),
                followUp.getUpdatedAt(),
                followUp.getVersion()
        );
    }
}