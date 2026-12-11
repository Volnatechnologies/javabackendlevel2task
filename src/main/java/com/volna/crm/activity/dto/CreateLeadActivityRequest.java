package com.volna.crm.activity.dto;

import com.volna.crm.activity.entity.ActivityType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record CreateLeadActivityRequest(
        @NotNull(message = "activityType is required")
        ActivityType activityType,

        @NotBlank(message = "summary is required")
        @Size(max = 255, message = "summary must not exceed 255 characters")
        String summary,

        @Size(max = 5000, message = "details must not exceed 5000 characters")
        String details,

        Instant occurredAt
) {
}