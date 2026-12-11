package com.volna.crm.followup.dto;

import com.volna.crm.lead.entity.Lead;
import com.volna.crm.lead.entity.LeadStatus;

import java.util.UUID;

public record LeadSummaryResponse(
        UUID id,
        String fullName,
        String companyName,
        LeadStatus status
) {
    public static LeadSummaryResponse from(Lead lead) {
        if (lead == null) {
            return null;
        }
        return new LeadSummaryResponse(
                lead.getId(),
                lead.getFullName(),
                lead.getCompanyName(),
                lead.getStatus()
        );
    }
}