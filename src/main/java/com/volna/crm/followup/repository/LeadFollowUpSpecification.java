package com.volna.crm.followup.repository;

import com.volna.crm.followup.entity.FollowUpPriority;
import com.volna.crm.followup.entity.FollowUpStatus;
import com.volna.crm.followup.entity.LeadFollowUp;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class LeadFollowUpSpecification {

    private LeadFollowUpSpecification() {
    }

    public static Specification<LeadFollowUp> withFilters(
            UUID tenantId,
            UUID leadId,
            FollowUpStatus status,
            UUID assignedTo,
            FollowUpPriority priority,
            Instant dueAfter,
            Instant dueBefore,
            Boolean overdueOnly,
            Instant now
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));

            if (leadId != null) {
                predicates.add(cb.equal(root.get("leadId"), leadId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (assignedTo != null) {
                predicates.add(cb.equal(root.get("assignedTo"), assignedTo));
            }
            if (priority != null) {
                predicates.add(cb.equal(root.get("priority"), priority));
            }
            if (dueAfter != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("dueAt"), dueAfter));
            }
            if (dueBefore != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("dueAt"), dueBefore));
            }
            if (Boolean.TRUE.equals(overdueOnly)) {
                predicates.add(cb.equal(root.get("status"), FollowUpStatus.PENDING));
                predicates.add(cb.lessThan(root.get("dueAt"), now));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}