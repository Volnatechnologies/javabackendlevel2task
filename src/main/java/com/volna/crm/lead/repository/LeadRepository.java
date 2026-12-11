package com.volna.crm.lead.repository;

import com.volna.crm.lead.entity.Lead;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LeadRepository extends JpaRepository<Lead, UUID>, JpaSpecificationExecutor<Lead> {
    Optional<Lead> findByIdAndTenantIdAndDeletedAtIsNull(UUID id, UUID tenantId);
    boolean existsByIdAndTenantIdAndDeletedAtIsNull(UUID id, UUID tenantId);
    List<Lead> findAllByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);
    boolean existsByTenantIdAndEmailIgnoreCaseAndDeletedAtIsNull(UUID tenantId, String email);
    boolean existsByTenantIdAndEmailIgnoreCaseAndDeletedAtIsNullAndIdNot(UUID tenantId, String email, UUID id);
}