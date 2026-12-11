package com.volna.crm.followup.dto;

import com.volna.crm.followup.entity.FollowUpPriority;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public class UpdateLeadFollowUpRequest {

    @Size(max = 255, message = "title must not exceed 255 characters")
    private String title;
    private boolean titlePresent;

    @Size(max = 5000, message = "description must not exceed 5000 characters")
    private String description;
    private boolean descriptionPresent;

    private Instant dueAt;
    private boolean dueAtPresent;

    private FollowUpPriority priority;
    private boolean priorityPresent;

    private UUID assignedTo;
    private boolean assignedToPresent;

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
        this.titlePresent = true;
    }

    public boolean isTitlePresent() {
        return titlePresent;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
        this.descriptionPresent = true;
    }

    public boolean isDescriptionPresent() {
        return descriptionPresent;
    }

    public Instant getDueAt() {
        return dueAt;
    }

    public void setDueAt(Instant dueAt) {
        this.dueAt = dueAt;
        this.dueAtPresent = true;
    }

    public boolean isDueAtPresent() {
        return dueAtPresent;
    }

    public FollowUpPriority getPriority() {
        return priority;
    }

    public void setPriority(FollowUpPriority priority) {
        this.priority = priority;
        this.priorityPresent = true;
    }

    public boolean isPriorityPresent() {
        return priorityPresent;
    }

    public UUID getAssignedTo() {
        return assignedTo;
    }

    public void setAssignedTo(UUID assignedTo) {
        this.assignedTo = assignedTo;
        this.assignedToPresent = true;
    }

    public boolean isAssignedToPresent() {
        return assignedToPresent;
    }

    public boolean hasAnyField() {
        return titlePresent || descriptionPresent || dueAtPresent || priorityPresent || assignedToPresent;
    }
}