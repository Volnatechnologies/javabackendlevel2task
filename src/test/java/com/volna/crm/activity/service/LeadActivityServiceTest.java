package com.volna.crm.activity.service;

import com.volna.crm.activity.dto.CreateLeadActivityRequest;
import com.volna.crm.activity.dto.LeadActivityResponse;
import com.volna.crm.activity.entity.ActivityType;
import com.volna.crm.activity.entity.LeadActivity;
import com.volna.crm.activity.repository.LeadActivityRepository;
import com.volna.crm.lead.repository.LeadRepository;
import com.volna.crm.security.AuthenticatedUser;
import com.volna.crm.user.User;
import com.volna.crm.user.UserRepository;
import com.volna.crm.user.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LeadActivityServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-11T10:00:00Z");

    @Mock
    private LeadActivityRepository leadActivityRepository;

    @Mock
    private LeadRepository leadRepository;

    @Mock
    private UserRepository userRepository;

    private LeadActivityService service;
    private UUID tenantId;
    private UUID leadId;
    private AuthenticatedUser currentUser;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        service = new LeadActivityService(leadActivityRepository, leadRepository, userRepository, fixedClock);
        tenantId = UUID.randomUUID();
        leadId = UUID.randomUUID();
        currentUser = new AuthenticatedUser(UUID.randomUUID(), tenantId, "rep@volna.com", UserRole.USER);
    }

    @Test
    void createActivityDefaultsOccurredAtToClockAndTrimsFields() {
        when(leadRepository.existsByIdAndTenantIdAndDeletedAtIsNull(leadId, tenantId)).thenReturn(true);
        when(leadActivityRepository.save(any(LeadActivity.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateLeadActivityRequest request = new CreateLeadActivityRequest(
                ActivityType.CALL,
                "  Intro discovery call  ",
                "  Discussed pricing tiers  ",
                null
        );

        LeadActivityResponse response = service.createActivity(leadId, request, currentUser);

        assertEquals(leadId, response.leadId());
        assertEquals(ActivityType.CALL, response.activityType());
        assertEquals("Intro discovery call", response.summary());
        assertEquals("Discussed pricing tiers", response.details());
        assertEquals(FIXED_NOW, response.occurredAt());
        assertEquals(FIXED_NOW, response.createdAt());
        assertEquals(currentUser.userId(), response.createdBy().id());
    }

    @Test
    void createActivityThrows404WhenLeadNotInTenant() {
        when(leadRepository.existsByIdAndTenantIdAndDeletedAtIsNull(leadId, tenantId)).thenReturn(false);

        CreateLeadActivityRequest request = new CreateLeadActivityRequest(
                ActivityType.NOTE, "Note", null, FIXED_NOW
        );

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.createActivity(leadId, request, currentUser)
        );
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(leadActivityRepository, never()).save(any());
    }

    @Test
    void getTimelineCapsPageSizeAddsIdTieBreakerAndBatchLoadsActors() {
        UUID actor1 = currentUser.userId();
        UUID actor2 = UUID.randomUUID();

        LeadActivity a1 = new LeadActivity(
                UUID.randomUUID(), tenantId, leadId, ActivityType.EMAIL,
                "Sent proposal", null, FIXED_NOW, actor1, FIXED_NOW
        );
        LeadActivity a2 = new LeadActivity(
                UUID.randomUUID(), tenantId, leadId, ActivityType.CALL,
                "Follow-up call", null, FIXED_NOW.minusSeconds(3600), actor2, FIXED_NOW
        );

        when(leadRepository.existsByIdAndTenantIdAndDeletedAtIsNull(leadId, tenantId)).thenReturn(true);
        when(leadActivityRepository.findByTenantIdAndLeadId(eq(tenantId), eq(leadId), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(a1, a2)));

        User u1 = new User(actor1, tenantId, "rep@volna.com", "hash", UserRole.USER, true, FIXED_NOW);
        User u2 = new User(actor2, tenantId, "mgr@volna.com", "hash", UserRole.MANAGER, true, FIXED_NOW);
        when(userRepository.findAllByTenantIdAndIdIn(eq(tenantId), eq(Set.of(actor1, actor2))))
                .thenReturn(List.of(u1, u2));

        Page<LeadActivityResponse> result = service.getTimeline(leadId, PageRequest.of(0, 500), currentUser);

        assertEquals(2, result.getContent().size());
        assertEquals("rep@volna.com", result.getContent().get(0).createdBy().email());
        assertEquals("mgr@volna.com", result.getContent().get(1).createdBy().email());

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(leadActivityRepository).findByTenantIdAndLeadId(eq(tenantId), eq(leadId), pageableCaptor.capture());
        Pageable captured = pageableCaptor.getValue();
        assertEquals(100, captured.getPageSize());
        assertEquals(Sort.by(Sort.Direction.DESC, "occurredAt", "id"), captured.getSort());
        verify(userRepository, times(1)).findAllByTenantIdAndIdIn(eq(tenantId), any());
    }

    @Test
    void getTimelineRejectsUnsupportedSortField() {
        when(leadRepository.existsByIdAndTenantIdAndDeletedAtIsNull(leadId, tenantId)).thenReturn(true);
        Pageable badSort = PageRequest.of(0, 20, Sort.by("passwordHash"));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.getTimeline(leadId, badSort, currentUser)
        );
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }
}