package com.volna.crm.activity.service;

import com.volna.crm.activity.dto.CreateLeadActivityRequest;
import com.volna.crm.activity.dto.LeadActivityResponse;
import com.volna.crm.activity.entity.LeadActivity;
import com.volna.crm.activity.repository.LeadActivityRepository;
import com.volna.crm.common.PaginationUtils;
import com.volna.crm.common.UserSummaryResponse;
import com.volna.crm.lead.repository.LeadRepository;
import com.volna.crm.security.AuthenticatedUser;
import com.volna.crm.user.User;
import com.volna.crm.user.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class LeadActivityService {

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "occurredAt");
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("occurredAt", "createdAt", "activityType", "id");

    private final LeadActivityRepository leadActivityRepository;
    private final LeadRepository leadRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public LeadActivityService(
            LeadActivityRepository leadActivityRepository,
            LeadRepository leadRepository,
            UserRepository userRepository,
            Clock clock
    ) {
        this.leadActivityRepository = leadActivityRepository;
        this.leadRepository = leadRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    @Transactional
    public LeadActivityResponse createActivity(
            UUID leadId,
            CreateLeadActivityRequest request,
            AuthenticatedUser currentUser
    ) {
        ensureLeadExistsInTenant(leadId, currentUser.tenantId());

        Instant now = clock.instant();
        Instant occurredAt = request.occurredAt() != null ? request.occurredAt() : now;
        String summary = request.summary().trim();
        String details = request.details() != null ? request.details().trim() : null;

        LeadActivity activity = new LeadActivity(
                UUID.randomUUID(),
                currentUser.tenantId(),
                leadId,
                request.activityType(),
                summary,
                details,
                occurredAt,
                currentUser.userId(),
                now
        );

        LeadActivity saved = leadActivityRepository.save(activity);
        UserSummaryResponse actor = new UserSummaryResponse(
                currentUser.userId(),
                currentUser.email(),
                currentUser.role()
        );
        return LeadActivityResponse.from(saved, actor);
    }

    @Transactional(readOnly = true)
    public Page<LeadActivityResponse> getTimeline(
            UUID leadId,
            Pageable pageable,
            AuthenticatedUser currentUser
    ) {
        ensureLeadExistsInTenant(leadId, currentUser.tenantId());

        Pageable sanitized = PaginationUtils.sanitize(
                pageable,
                DEFAULT_SORT,
                ALLOWED_SORT_FIELDS,
                Sort.Direction.DESC
        );

        Page<LeadActivity> page = leadActivityRepository.findByTenantIdAndLeadId(
                currentUser.tenantId(),
                leadId,
                sanitized
        );

        Set<UUID> actorIds = page.getContent().stream()
                .map(LeadActivity::getCreatedBy)
                .collect(Collectors.toSet());

        Map<UUID, UserSummaryResponse> actorsById = actorIds.isEmpty()
                ? Map.of()
                : userRepository.findAllByTenantIdAndIdIn(currentUser.tenantId(), actorIds).stream()
                .collect(Collectors.toMap(User::getId, UserSummaryResponse::from));

        return page.map(activity -> LeadActivityResponse.from(
                activity,
                actorsById.get(activity.getCreatedBy())
        ));
    }

    private void ensureLeadExistsInTenant(UUID leadId, UUID tenantId) {
        if (!leadRepository.existsByIdAndTenantIdAndDeletedAtIsNull(leadId, tenantId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Lead not found");
        }
    }
}