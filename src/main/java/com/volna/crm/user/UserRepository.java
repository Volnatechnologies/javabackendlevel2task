package com.volna.crm.user;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByTenantIdAndEmailIgnoreCase(UUID tenantId, String email);
    Optional<User> findByTenantIdAndId(UUID tenantId, UUID id);
    List<User> findAllByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);
    Optional<User> findFirstByEmailIgnoreCase(String email);
}