package com.volna.crm.followup.repository;

import com.volna.crm.followup.entity.LeadFollowUp;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;
import java.util.UUID;

public interface LeadFollowUpRepository
        extends JpaRepository<LeadFollowUp, UUID>, JpaSpecificationExecutor<LeadFollowUp> {

    Optional<LeadFollowUp> findByIdAndTenantId(UUID id, UUID tenantId);
}