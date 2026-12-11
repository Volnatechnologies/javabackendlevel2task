package com.volna.crm.followup.controller;

import com.volna.crm.followup.dto.CreateLeadFollowUpRequest;
import com.volna.crm.followup.dto.LeadFollowUpResponse;
import com.volna.crm.followup.dto.UpdateLeadFollowUpRequest;
import com.volna.crm.followup.entity.FollowUpPriority;
import com.volna.crm.followup.entity.FollowUpStatus;
import com.volna.crm.followup.service.LeadFollowUpService;
import com.volna.crm.security.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class LeadFollowUpController {

    private final LeadFollowUpService followUpService;

    public LeadFollowUpController(LeadFollowUpService followUpService) {
        this.followUpService = followUpService;
    }

    @PostMapping("/leads/{leadId}/follow-ups")
    public ResponseEntity<LeadFollowUpResponse> createFollowUp(
            @PathVariable UUID leadId,
            @Valid @RequestBody CreateLeadFollowUpRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser
    ) {
        LeadFollowUpResponse created = followUpService.createFollowUp(leadId, request, currentUser);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/leads/{leadId}/follow-ups")
    public ResponseEntity<Page<LeadFollowUpResponse>> listLeadFollowUps(
            @PathVariable UUID leadId,
            @RequestParam(required = false) FollowUpStatus status,
            @RequestParam(required = false) UUID assignedTo,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @PageableDefault(size = 20) Pageable pageable,
            @AuthenticationPrincipal AuthenticatedUser currentUser
    ) {
        return ResponseEntity.ok(
                followUpService.listLeadFollowUps(leadId, status, assignedTo, from, to, pageable, currentUser)
        );
    }

    @GetMapping("/follow-ups")
    public ResponseEntity<Page<LeadFollowUpResponse>> listWorkQueue(
            @RequestParam(required = false) FollowUpStatus status,
            @RequestParam(required = false) UUID assignedTo,
            @RequestParam(required = false) FollowUpPriority priority,
            @RequestParam(required = false) Instant dueAfter,
            @RequestParam(required = false) Instant dueBefore,
            @RequestParam(required = false) Boolean overdueOnly,
            @PageableDefault(size = 20) Pageable pageable,
            @AuthenticationPrincipal AuthenticatedUser currentUser
    ) {
        return ResponseEntity.ok(
                followUpService.listWorkQueue(
                        status, assignedTo, priority, dueAfter, dueBefore, overdueOnly, pageable, currentUser
                )
        );
    }

    @GetMapping("/follow-ups/{id}")
    public ResponseEntity<LeadFollowUpResponse> getFollowUp(
            @PathVariable UUID id,
            @AuthenticationPrincipal AuthenticatedUser currentUser
    ) {
        return ResponseEntity.ok(followUpService.getFollowUp(id, currentUser));
    }

    @PatchMapping("/follow-ups/{id}")
    public ResponseEntity<LeadFollowUpResponse> updateFollowUp(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateLeadFollowUpRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser
    ) {
        return ResponseEntity.ok(followUpService.updateFollowUp(id, request, currentUser));
    }

    @PostMapping("/follow-ups/{id}/complete")
    public ResponseEntity<LeadFollowUpResponse> completeFollowUp(
            @PathVariable UUID id,
            @AuthenticationPrincipal AuthenticatedUser currentUser
    ) {
        return ResponseEntity.ok(followUpService.completeFollowUp(id, currentUser));
    }

    @PostMapping("/follow-ups/{id}/cancel")
    public ResponseEntity<LeadFollowUpResponse> cancelFollowUp(
            @PathVariable UUID id,
            @AuthenticationPrincipal AuthenticatedUser currentUser
    ) {
        return ResponseEntity.ok(followUpService.cancelFollowUp(id, currentUser));
    }
}