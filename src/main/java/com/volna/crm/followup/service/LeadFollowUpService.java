package com.volna.crm.followup.service;

import com.volna.crm.common.PaginationUtils;
import com.volna.crm.common.UserSummaryResponse;
import com.volna.crm.followup.dto.CreateLeadFollowUpRequest;
import com.volna.crm.followup.dto.LeadFollowUpResponse;
import com.volna.crm.followup.dto.LeadSummaryResponse;
import com.volna.crm.followup.dto.UpdateLeadFollowUpRequest;
import com.volna.crm.followup.entity.FollowUpPriority;
import com.volna.crm.followup.entity.FollowUpStatus;
import com.volna.crm.followup.entity.LeadFollowUp;
import com.volna.crm.followup.repository.LeadFollowUpRepository;
import com.volna.crm.followup.repository.LeadFollowUpSpecification;
import com.volna.crm.lead.entity.Lead;
import com.volna.crm.lead.repository.LeadRepository;
import com.volna.crm.security.AuthenticatedUser;
import com.volna.crm.user.User;
import com.volna.crm.user.UserRepository;
import com.volna.crm.user.UserRole;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class LeadFollowUpService {

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.ASC, "dueAt");
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "dueAt", "createdAt", "updatedAt", "priority", "status", "id"
    );

    private final LeadFollowUpRepository followUpRepository;
    private final LeadRepository leadRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public LeadFollowUpService(
            LeadFollowUpRepository followUpRepository,
            LeadRepository leadRepository,
            UserRepository userRepository,
            Clock clock
    ) {
        this.followUpRepository = followUpRepository;
        this.leadRepository = leadRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    @Transactional
    public LeadFollowUpResponse createFollowUp(
            UUID leadId,
            CreateLeadFollowUpRequest request,
            AuthenticatedUser currentUser
    ) {
        Lead lead = leadRepository.findByIdAndTenantIdAndDeletedAtIsNull(leadId, currentUser.tenantId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Lead not found"));

        UUID assigneeId = request.assignedTo();
        User assignee = null;
        if (assigneeId != null) {
            enforceAssignmentPermission(currentUser, null, assigneeId);
            assignee = validateAssigneeInTenant(assigneeId, currentUser.tenantId());
        }

        Instant now = clock.instant();
        String title = request.title().trim();
        String description = normalizeOptionalText(request.description());

        LeadFollowUp followUp = new LeadFollowUp(
                UUID.randomUUID(),
                currentUser.tenantId(),
                lead.getId(),
                title,
                description,
                request.dueAt(),
                request.priority(),
                FollowUpStatus.PENDING,
                assigneeId,
                currentUser.userId(),
                now,
                now
        );

        LeadFollowUp saved = followUpRepository.saveAndFlush(followUp);
        UserSummaryResponse creatorSummary = new UserSummaryResponse(
                currentUser.userId(),
                currentUser.email(),
                currentUser.role()
        );
        return LeadFollowUpResponse.from(
                saved,
                LeadSummaryResponse.from(lead),
                UserSummaryResponse.from(assignee),
                creatorSummary,
                null,
                null,
                now
        );
    }

    @Transactional(readOnly = true)
    public Page<LeadFollowUpResponse> listLeadFollowUps(
            UUID leadId,
            FollowUpStatus status,
            UUID assignedTo,
            Instant from,
            Instant to,
            Pageable pageable,
            AuthenticatedUser currentUser
    ) {
        if (!leadRepository.existsByIdAndTenantIdAndDeletedAtIsNull(leadId, currentUser.tenantId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Lead not found");
        }
        validateDateWindow(from, to);

        Instant now = clock.instant();
        Pageable sanitized = PaginationUtils.sanitize(
                pageable, DEFAULT_SORT, ALLOWED_SORT_FIELDS, Sort.Direction.ASC
        );

        Specification<LeadFollowUp> spec = LeadFollowUpSpecification.withFilters(
                currentUser.tenantId(), leadId, status, assignedTo, null, from, to, null, now
        );

        Page<LeadFollowUp> page = followUpRepository.findAll(spec, sanitized);
        return mapPage(page, currentUser.tenantId(), now);
    }

    @Transactional(readOnly = true)
    public Page<LeadFollowUpResponse> listWorkQueue(
            FollowUpStatus status,
            UUID assignedTo,
            FollowUpPriority priority,
            Instant dueAfter,
            Instant dueBefore,
            Boolean overdueOnly,
            Pageable pageable,
            AuthenticatedUser currentUser
    ) {
        validateDateWindow(dueAfter, dueBefore);

        Instant now = clock.instant();
        Pageable sanitized = PaginationUtils.sanitize(
                pageable, DEFAULT_SORT, ALLOWED_SORT_FIELDS, Sort.Direction.ASC
        );

        Specification<LeadFollowUp> spec = LeadFollowUpSpecification.withFilters(
                currentUser.tenantId(), null, status, assignedTo, priority, dueAfter, dueBefore, overdueOnly, now
        );

        Page<LeadFollowUp> page = followUpRepository.findAll(spec, sanitized);
        return mapPage(page, currentUser.tenantId(), now);
    }

    @Transactional(readOnly = true)
    public LeadFollowUpResponse getFollowUp(UUID id, AuthenticatedUser currentUser) {
        LeadFollowUp followUp = findTenantScopedFollowUp(id, currentUser.tenantId());
        return mapSingle(followUp, currentUser.tenantId(), clock.instant());
    }

    @Transactional
    public LeadFollowUpResponse updateFollowUp(
            UUID id,
            UpdateLeadFollowUpRequest request,
            AuthenticatedUser currentUser
    ) {
        if (!request.hasAnyField()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At least one updatable field must be provided");
        }

        LeadFollowUp followUp = findTenantScopedFollowUp(id, currentUser.tenantId());
        ensurePending(followUp, "Only PENDING follow-ups can be updated");

        if (request.isTitlePresent()) {
            if (request.getTitle() == null || request.getTitle().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "title cannot be null or blank");
            }
            followUp.setTitle(request.getTitle().trim());
        }

        if (request.isDescriptionPresent()) {
            followUp.setDescription(normalizeOptionalText(request.getDescription()));
        }

        if (request.isDueAtPresent()) {
            if (request.getDueAt() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "dueAt cannot be null");
            }
            followUp.setDueAt(request.getDueAt());
        }

        if (request.isPriorityPresent()) {
            if (request.getPriority() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "priority cannot be null");
            }
            followUp.setPriority(request.getPriority());
        }

        if (request.isAssignedToPresent()) {
            UUID currentAssignee = followUp.getAssignedTo();
            UUID newAssignee = request.getAssignedTo();
            if (!Objects.equals(currentAssignee, newAssignee)) {
                enforceAssignmentPermission(currentUser, currentAssignee, newAssignee);
                if (newAssignee != null) {
                    validateAssigneeInTenant(newAssignee, currentUser.tenantId());
                }
                followUp.setAssignedTo(newAssignee);
            }
        }

        Instant now = clock.instant();
        followUp.setUpdatedAt(now);
        LeadFollowUp saved = followUpRepository.saveAndFlush(followUp);
        return mapSingle(saved, currentUser.tenantId(), now);
    }

    @Transactional
    public LeadFollowUpResponse completeFollowUp(UUID id, AuthenticatedUser currentUser) {
        LeadFollowUp followUp = findTenantScopedFollowUp(id, currentUser.tenantId());
        ensurePending(followUp, "Follow-up is already " + followUp.getStatus() + " and cannot be completed");

        Instant now = clock.instant();
        followUp.markCompleted(currentUser.userId(), now);
        LeadFollowUp saved = followUpRepository.saveAndFlush(followUp);
        return mapSingle(saved, currentUser.tenantId(), now);
    }

    @Transactional
    public LeadFollowUpResponse cancelFollowUp(UUID id, AuthenticatedUser currentUser) {
        LeadFollowUp followUp = findTenantScopedFollowUp(id, currentUser.tenantId());
        ensurePending(followUp, "Follow-up is already " + followUp.getStatus() + " and cannot be cancelled");

        Instant now = clock.instant();
        followUp.markCancelled(currentUser.userId(), now);
        LeadFollowUp saved = followUpRepository.saveAndFlush(followUp);
        return mapSingle(saved, currentUser.tenantId(), now);
    }

    private LeadFollowUp findTenantScopedFollowUp(UUID id, UUID tenantId) {
        return followUpRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Follow-up not found"));
    }

    private void ensurePending(LeadFollowUp followUp, String message) {
        if (followUp.getStatus() != FollowUpStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, message);
        }
    }

    private void enforceAssignmentPermission(
            AuthenticatedUser currentUser,
            UUID currentAssignee,
            UUID newAssignee
    ) {
        boolean isPrivileged = currentUser.role() == UserRole.ADMIN || currentUser.role() == UserRole.MANAGER;
        if (isPrivileged) {
            return;
        }
        boolean touchesOtherAssignee = (newAssignee != null && !newAssignee.equals(currentUser.userId()))
                || (currentAssignee != null && !currentAssignee.equals(currentUser.userId()));
        if (touchesOtherAssignee) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only ADMIN or MANAGER can assign or reassign follow-ups for other users"
            );
        }
    }

    private User validateAssigneeInTenant(UUID assigneeId, UUID tenantId) {
        User assignee = userRepository.findByTenantIdAndId(tenantId, assigneeId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Assignee does not exist in the current tenant"
                ));
        if (!assignee.isActive()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assignee is inactive");
        }
        return assignee;
    }

    private void validateDateWindow(Instant from, Instant to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Start timestamp must be before or equal to end timestamp"
            );
        }
    }

    private String normalizeOptionalText(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        return text.trim();
    }

    private LeadFollowUpResponse mapSingle(LeadFollowUp followUp, UUID tenantId, Instant now) {
        LeadSummaryResponse lead = leadRepository.findAllByTenantIdAndIdIn(tenantId, List.of(followUp.getLeadId()))
                .stream()
                .findFirst()
                .map(LeadSummaryResponse::from)
                .orElse(null);

        Map<UUID, UserSummaryResponse> usersById = loadUsersById(tenantId, List.of(followUp));
        return toResponse(followUp, lead, usersById, now);
    }

    private Page<LeadFollowUpResponse> mapPage(Page<LeadFollowUp> page, UUID tenantId, Instant now) {
        List<LeadFollowUp> content = page.getContent();
        if (content.isEmpty()) {
            return page.map(f -> null);
        }

        Set<UUID> leadIds = content.stream()
                .map(LeadFollowUp::getLeadId)
                .collect(Collectors.toSet());
        Map<UUID, LeadSummaryResponse> leadsById = leadRepository.findAllByTenantIdAndIdIn(tenantId, leadIds)
                .stream()
                .collect(Collectors.toMap(Lead::getId, LeadSummaryResponse::from));

        Map<UUID, UserSummaryResponse> usersById = loadUsersById(tenantId, content);

        return page.map(followUp -> toResponse(
                followUp,
                leadsById.get(followUp.getLeadId()),
                usersById,
                now
        ));
    }

    private Map<UUID, UserSummaryResponse> loadUsersById(UUID tenantId, List<LeadFollowUp> followUps) {
        Set<UUID> userIds = new HashSet<>();
        for (LeadFollowUp followUp : followUps) {
            if (followUp.getAssignedTo() != null) {
                userIds.add(followUp.getAssignedTo());
            }
            if (followUp.getCreatedBy() != null) {
                userIds.add(followUp.getCreatedBy());
            }
            if (followUp.getCompletedBy() != null) {
                userIds.add(followUp.getCompletedBy());
            }
            if (followUp.getCancelledBy() != null) {
                userIds.add(followUp.getCancelledBy());
            }
        }
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return userRepository.findAllByTenantIdAndIdIn(tenantId, userIds).stream()
                .collect(Collectors.toMap(User::getId, UserSummaryResponse::from));
    }

    private LeadFollowUpResponse toResponse(
            LeadFollowUp followUp,
            LeadSummaryResponse lead,
            Map<UUID, UserSummaryResponse> usersById,
            Instant now
    ) {
        return LeadFollowUpResponse.from(
                followUp,
                lead,
                followUp.getAssignedTo() != null ? usersById.get(followUp.getAssignedTo()) : null,
                usersById.get(followUp.getCreatedBy()),
                followUp.getCompletedBy() != null ? usersById.get(followUp.getCompletedBy()) : null,
                followUp.getCancelledBy() != null ? usersById.get(followUp.getCancelledBy()) : null,
                now
        );
    }
}