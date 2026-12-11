package com.volna.crm.followup.dto;

import com.volna.crm.followup.entity.FollowUpPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public record CreateLeadFollowUpRequest(
        @NotBlank(message = "title is required")
        @Size(max = 255, message = "title must not exceed 255 characters")
        String title,

        @Size(max = 5000, message = "description must not exceed 5000 characters")
        String description,

        @NotNull(message = "dueAt is required")
        Instant dueAt,

        @NotNull(message = "priority is required")
        FollowUpPriority priority,

        UUID assignedTo
) {
}