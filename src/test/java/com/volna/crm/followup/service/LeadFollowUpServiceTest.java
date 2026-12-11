package com.volna.crm.followup.service;

import com.volna.crm.followup.dto.CreateLeadFollowUpRequest;
import com.volna.crm.followup.dto.LeadFollowUpResponse;
import com.volna.crm.followup.dto.UpdateLeadFollowUpRequest;
import com.volna.crm.followup.entity.FollowUpPriority;
import com.volna.crm.followup.entity.FollowUpStatus;
import com.volna.crm.followup.entity.LeadFollowUp;
import com.volna.crm.followup.repository.LeadFollowUpRepository;
import com.volna.crm.lead.entity.Lead;
import com.volna.crm.lead.entity.LeadSource;
import com.volna.crm.lead.entity.LeadStatus;
import com.volna.crm.lead.repository.LeadRepository;
import com.volna.crm.security.AuthenticatedUser;
import com.volna.crm.user.User;
import com.volna.crm.user.UserRepository;
import com.volna.crm.user.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LeadFollowUpServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-11T10:00:00Z");

    @Mock
    private LeadFollowUpRepository followUpRepository;

    @Mock
    private LeadRepository leadRepository;

    @Mock
    private UserRepository userRepository;

    private LeadFollowUpService service;
    private UUID tenantId;
    private UUID leadId;
    private Lead activeLead;
    private AuthenticatedUser managerUser;
    private AuthenticatedUser regularUser;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        service = new LeadFollowUpService(followUpRepository, leadRepository, userRepository, fixedClock);
        tenantId = UUID.randomUUID();
        leadId = UUID.randomUUID();
        activeLead = new Lead(
                leadId, tenantId, "Aarav Sharma", "aarav@example.com", null,
                "Acme India", LeadSource.WEBSITE, LeadStatus.NEW, null, FIXED_NOW, FIXED_NOW
        );
        managerUser = new AuthenticatedUser(UUID.randomUUID(), tenantId, "mgr@volna.com", UserRole.MANAGER);
        regularUser = new AuthenticatedUser(UUID.randomUUID(), tenantId, "user@volna.com", UserRole.USER);
    }

    @Test
    void createFollowUpComputesOverdueDeterministicallyWithFixedClock() {
        when(leadRepository.findByIdAndTenantIdAndDeletedAtIsNull(leadId, tenantId))
                .thenReturn(Optional.of(activeLead));
        when(followUpRepository.saveAndFlush(any(LeadFollowUp.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        // 1 second before FIXED_NOW -> overdue = true
        CreateLeadFollowUpRequest pastDue = new CreateLeadFollowUpRequest(
                "Send contract", "Final review", FIXED_NOW.minusSeconds(1), FollowUpPriority.HIGH, null
        );
        LeadFollowUpResponse overdueRes = service.createFollowUp(leadId, pastDue, managerUser);
        assertTrue(overdueRes.overdue());
        assertEquals(FollowUpStatus.PENDING, overdueRes.status());

        // Exactly equal to FIXED_NOW -> overdue = false (strictly before)
        CreateLeadFollowUpRequest exactBoundary = new CreateLeadFollowUpRequest(
                "Boundary check", null, FIXED_NOW, FollowUpPriority.MEDIUM, null
        );
        LeadFollowUpResponse boundaryRes = service.createFollowUp(leadId, exactBoundary, managerUser);
        assertFalse(boundaryRes.overdue());
    }

    @Test
    void regularUserCannotAssignFollowUpToAnotherUser() {
        when(leadRepository.findByIdAndTenantIdAndDeletedAtIsNull(leadId, tenantId))
                .thenReturn(Optional.of(activeLead));

        CreateLeadFollowUpRequest request = new CreateLeadFollowUpRequest(
                "Call client", null, FIXED_NOW.plusSeconds(3600), FollowUpPriority.LOW, managerUser.userId()
        );

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.createFollowUp(leadId, request, regularUser)
        );
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(followUpRepository, never()).saveAndFlush(any());
    }

    @Test
    void createFollowUpRejectsInactiveAssignee() {
        UUID inactiveId = UUID.randomUUID();
        User inactive = new User(inactiveId, tenantId, "old@volna.com", "hash", UserRole.USER, false, FIXED_NOW);

        when(leadRepository.findByIdAndTenantIdAndDeletedAtIsNull(leadId, tenantId))
                .thenReturn(Optional.of(activeLead));
        when(userRepository.findByTenantIdAndId(tenantId, inactiveId))
                .thenReturn(Optional.of(inactive));

        CreateLeadFollowUpRequest request = new CreateLeadFollowUpRequest(
                "Assign inactive", null, FIXED_NOW.plusSeconds(3600), FollowUpPriority.MEDIUM, inactiveId
        );

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.createFollowUp(leadId, request, managerUser)
        );
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    @Test
    void updateFollowUpDistinguishesOmittedFieldsFromExplicitNull() {
        UUID followUpId = UUID.randomUUID();
        LeadFollowUp existing = new LeadFollowUp(
                followUpId, tenantId, leadId, "Original Title", "Original Notes",
                FIXED_NOW.plusSeconds(7200), FollowUpPriority.HIGH, FollowUpStatus.PENDING,
                regularUser.userId(), managerUser.userId(), FIXED_NOW.minusSeconds(60), FIXED_NOW.minusSeconds(60)
        );

        when(followUpRepository.findByIdAndTenantId(followUpId, tenantId)).thenReturn(Optional.of(existing));
        when(followUpRepository.saveAndFlush(any(LeadFollowUp.class))).thenAnswer(inv -> inv.getArgument(0));
        when(leadRepository.findAllByTenantIdAndIdIn(eq(tenantId), any())).thenReturn(List.of(activeLead));

        // Explicitly clear description & assignedTo, leave title/dueAt/priority omitted
        UpdateLeadFollowUpRequest patch = new UpdateLeadFollowUpRequest();
        patch.setDescription(null);
        patch.setAssignedTo(null);

        LeadFollowUpResponse updated = service.updateFollowUp(followUpId, patch, managerUser);

        assertEquals("Original Title", updated.title());
        assertEquals(FollowUpPriority.HIGH, updated.priority());
        assertNull(updated.description());
        assertNull(updated.assignedTo());
        assertEquals(FIXED_NOW, updated.updatedAt());
    }

    @Test
    void updateFollowUpRejectsEmptyPayloadAndNullRequiredFields() {
        UUID followUpId = UUID.randomUUID();
        UpdateLeadFollowUpRequest empty = new UpdateLeadFollowUpRequest();

        ResponseStatusException emptyEx = assertThrows(
                ResponseStatusException.class,
                () -> service.updateFollowUp(followUpId, empty, managerUser)
        );
        assertEquals(HttpStatus.BAD_REQUEST, emptyEx.getStatusCode());

        LeadFollowUp existing = new LeadFollowUp(
                followUpId, tenantId, leadId, "Title", null,
                FIXED_NOW.plusSeconds(3600), FollowUpPriority.LOW, FollowUpStatus.PENDING,
                null, managerUser.userId(), FIXED_NOW, FIXED_NOW
        );
        when(followUpRepository.findByIdAndTenantId(followUpId, tenantId)).thenReturn(Optional.of(existing));

        UpdateLeadFollowUpRequest nullTitle = new UpdateLeadFollowUpRequest();
        nullTitle.setTitle(null);

        ResponseStatusException nullTitleEx = assertThrows(
                ResponseStatusException.class,
                () -> service.updateFollowUp(followUpId, nullTitle, managerUser)
        );
        assertEquals(HttpStatus.BAD_REQUEST, nullTitleEx.getStatusCode());
    }

    @Test
    void stateTransitionsRecordAuditMetadataAndBlockTerminalChanges() {
        UUID followUpId = UUID.randomUUID();
        LeadFollowUp followUp = new LeadFollowUp(
                followUpId, tenantId, leadId, "Demo call", null,
                FIXED_NOW.minusSeconds(300), FollowUpPriority.HIGH, FollowUpStatus.PENDING,
                regularUser.userId(), managerUser.userId(), FIXED_NOW.minusSeconds(600), FIXED_NOW.minusSeconds(600)
        );

        when(followUpRepository.findByIdAndTenantId(followUpId, tenantId)).thenReturn(Optional.of(followUp));
        when(followUpRepository.saveAndFlush(any(LeadFollowUp.class))).thenAnswer(inv -> inv.getArgument(0));
        when(leadRepository.findAllByTenantIdAndIdIn(eq(tenantId), any())).thenReturn(List.of(activeLead));

        LeadFollowUpResponse completed = service.completeFollowUp(followUpId, regularUser);
        assertEquals(FollowUpStatus.COMPLETED, completed.status());
        assertEquals(FIXED_NOW, completed.completedAt());
        assertFalse(completed.overdue());

        // Cancelling a COMPLETED follow-up must return 409 Conflict
        ResponseStatusException cancelEx = assertThrows(
                ResponseStatusException.class,
                () -> service.cancelFollowUp(followUpId, managerUser)
        );
        assertEquals(HttpStatus.CONFLICT, cancelEx.getStatusCode());

        // Updating a COMPLETED follow-up must return 409 Conflict
        UpdateLeadFollowUpRequest patch = new UpdateLeadFollowUpRequest();
        patch.setTitle("Late edit");
        ResponseStatusException updateEx = assertThrows(
                ResponseStatusException.class,
                () -> service.updateFollowUp(followUpId, patch, managerUser)
        );
        assertEquals(HttpStatus.CONFLICT, updateEx.getStatusCode());
    }

    @Test
    void listWorkQueueRejectsInvalidDateRange() {
        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.listWorkQueue(
                        null, null, null,
                        FIXED_NOW.plusSeconds(3600),
                        FIXED_NOW.minusSeconds(3600),
                        null,
                        PageRequest.of(0, 20),
                        managerUser
                )
        );
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }
}