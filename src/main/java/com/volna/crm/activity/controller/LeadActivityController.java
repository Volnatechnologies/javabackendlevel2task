package com.volna.crm.activity.controller;

import com.volna.crm.activity.dto.CreateLeadActivityRequest;
import com.volna.crm.activity.dto.LeadActivityResponse;
import com.volna.crm.activity.service.LeadActivityService;
import com.volna.crm.security.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/leads/{leadId}/activities")
public class LeadActivityController {

    private final LeadActivityService leadActivityService;

    public LeadActivityController(LeadActivityService leadActivityService) {
        this.leadActivityService = leadActivityService;
    }

    @PostMapping
    public ResponseEntity<LeadActivityResponse> createActivity(
            @PathVariable UUID leadId,
            @Valid @RequestBody CreateLeadActivityRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser
    ) {
        LeadActivityResponse created = leadActivityService.createActivity(leadId, request, currentUser);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public ResponseEntity<Page<LeadActivityResponse>> getTimeline(
            @PathVariable UUID leadId,
            @PageableDefault(size = 20) Pageable pageable,
            @AuthenticationPrincipal AuthenticatedUser currentUser
    ) {
        return ResponseEntity.ok(leadActivityService.getTimeline(leadId, pageable, currentUser));
    }
}