package com.volna.crm;

import com.jayway.jsonpath.JsonPath;
import com.volna.crm.security.JwtService;
import com.volna.crm.tenant.Tenant;
import com.volna.crm.tenant.TenantRepository;
import com.volna.crm.user.User;
import com.volna.crm.user.UserRepository;
import com.volna.crm.user.UserRole;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class ActivityAndFollowUpIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private MockMvc mockMvc;
    private User adminA;
    private User managerA;
    private User userA;
    private User inactiveUserA;
    private User adminB;
    private String adminAToken;
    private String managerAToken;
    private String userAToken;
    private String adminBToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(springSecurityFilterChain)
                .build();

        Instant now = Instant.now();
        String hash = passwordEncoder.encode("TestPass@123");

        Tenant tenantA = tenantRepository.save(new Tenant(UUID.randomUUID(), "Activity Tenant A", now));
        adminA = userRepository.save(new User(
                UUID.randomUUID(), tenantA.getId(), "admin-" + UUID.randomUUID() + "@a.com", hash, UserRole.ADMIN, true, now
        ));
        managerA = userRepository.save(new User(
                UUID.randomUUID(), tenantA.getId(), "mgr-" + UUID.randomUUID() + "@a.com", hash, UserRole.MANAGER, true, now
        ));
        userA = userRepository.save(new User(
                UUID.randomUUID(), tenantA.getId(), "user-" + UUID.randomUUID() + "@a.com", hash, UserRole.USER, true, now
        ));
        inactiveUserA = userRepository.save(new User(
                UUID.randomUUID(), tenantA.getId(), "inactive-" + UUID.randomUUID() + "@a.com", hash, UserRole.USER, false, now
        ));

        Tenant tenantB = tenantRepository.save(new Tenant(UUID.randomUUID(), "Activity Tenant B", now));
        adminB = userRepository.save(new User(
                UUID.randomUUID(), tenantB.getId(), "admin-" + UUID.randomUUID() + "@b.com", hash, UserRole.ADMIN, true, now
        ));

        adminAToken = jwtService.generateToken(adminA);
        managerAToken = jwtService.generateToken(managerA);
        userAToken = jwtService.generateToken(userA);
        adminBToken = jwtService.generateToken(adminB);
    }

    private String createLead(String token, String fullName) throws Exception {
        String payload = """
                {
                  "fullName": "%s",
                  "email": "lead-%s@example.com",
                  "companyName": "Volna Client",
                  "source": "WEBSITE"
                }
                """.formatted(fullName, UUID.randomUUID());

        String body = mockMvc.perform(post("/api/v1/leads")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return JsonPath.read(body, "$.id");
    }

    @Test
    void leadActivitiesTimelineOrderingValidationAndTenantIsolation() throws Exception {
        String leadId = createLead(adminAToken, "Ananya Iyer");

        Instant older = Instant.now().minus(2, ChronoUnit.DAYS);
        Instant middle = Instant.now().minus(1, ChronoUnit.DAYS);

        // Older activity
        mockMvc.perform(post("/api/v1/leads/" + leadId + "/activities")
                        .header("Authorization", "Bearer " + adminAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "activityType": "CALL",
                                  "summary": "Initial cold call",
                                  "occurredAt": "%s"
                                }
                                """.formatted(older)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.createdBy.email").value(adminA.getEmail()));

        // Middle activity
        mockMvc.perform(post("/api/v1/leads/" + leadId + "/activities")
                        .header("Authorization", "Bearer " + userAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "activityType": "EMAIL",
                                  "summary": "Sent brochure",
                                  "details": "Included annual plan PDF",
                                  "occurredAt": "%s"
                                }
                                """.formatted(middle)))
                .andExpect(status().isCreated());

        // Newest activity (occurredAt omitted -> defaults to now)
        mockMvc.perform(post("/api/v1/leads/" + leadId + "/activities")
                        .header("Authorization", "Bearer " + managerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "activityType": "MEETING",
                                  "summary": "Product demo completed"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.occurredAt").isNotEmpty());

        // Timeline returns newest-first (occurredAt DESC)
        mockMvc.perform(get("/api/v1/leads/" + leadId + "/activities")
                        .header("Authorization", "Bearer " + adminAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].summary").value("Product demo completed"))
                .andExpect(jsonPath("$.content[1].summary").value("Sent brochure"))
                .andExpect(jsonPath("$.content[2].summary").value("Initial cold call"));

        // Invalid sort field returns 400
        mockMvc.perform(get("/api/v1/leads/" + leadId + "/activities?sort=invalidField,desc")
                        .header("Authorization", "Bearer " + adminAToken))
                .andExpect(status().isBadRequest());

        // Tenant B cannot view or post activities on Tenant A's lead (non-disclosing 404)
        mockMvc.perform(get("/api/v1/leads/" + leadId + "/activities")
                        .header("Authorization", "Bearer " + adminBToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/leads/" + leadId + "/activities")
                        .header("Authorization", "Bearer " + adminBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "activityType": "NOTE",
                                  "summary": "Cross tenant attempt"
                                }
                                """))
                .andExpect(status().isNotFound());

        // Soft-deleting the lead blocks further activity access with 404
        mockMvc.perform(delete("/api/v1/leads/" + leadId)
                        .header("Authorization", "Bearer " + adminAToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/leads/" + leadId + "/activities")
                        .header("Authorization", "Bearer " + adminAToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void followUpLifecyclePartialUpdatesAndTerminalTransitions() throws Exception {
        String leadId = createLead(adminAToken, "Karthik Menon");
        Instant futureDue = Instant.now().plus(2, ChronoUnit.DAYS);

        // Schedule follow-up
        String createdBody = mockMvc.perform(post("/api/v1/leads/" + leadId + "/follow-ups")
                        .header("Authorization", "Bearer " + adminAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Send revised quote",
                                  "description": "Include volume discount",
                                  "dueAt": "%s",
                                  "priority": "HIGH",
                                  "assignedTo": "%s"
                                }
                                """.formatted(futureDue, userA.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.overdue").value(false))
                .andExpect(jsonPath("$.lead.fullName").value("Karthik Menon"))
                .andExpect(jsonPath("$.assignedTo.id").value(userA.getId().toString()))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String followUpId = JsonPath.read(createdBody, "$.id");

        // Partial PATCH updating only title preserves other fields
        mockMvc.perform(patch("/api/v1/follow-ups/" + followUpId)
                        .header("Authorization", "Bearer " + adminAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Send final enterprise quote"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Send final enterprise quote"))
                .andExpect(jsonPath("$.description").value("Include volume discount"))
                .andExpect(jsonPath("$.priority").value("HIGH"))
                .andExpect(jsonPath("$.assignedTo.id").value(userA.getId().toString()));

        // Explicit null clears optional description & assignedTo
        mockMvc.perform(patch("/api/v1/follow-ups/" + followUpId)
                        .header("Authorization", "Bearer " + adminAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "description": null,
                                  "assignedTo": null
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Send final enterprise quote"))
                .andExpect(jsonPath("$.description").doesNotExist())
                .andExpect(jsonPath("$.assignedTo").doesNotExist());

        // Explicit null on required field returns 400
        mockMvc.perform(patch("/api/v1/follow-ups/" + followUpId)
                        .header("Authorization", "Bearer " + adminAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": null
                                }
                                """))
                .andExpect(status().isBadRequest());

        // Complete follow-up -> sets completedBy and completedAt
        mockMvc.perform(post("/api/v1/follow-ups/" + followUpId + "/complete")
                        .header("Authorization", "Bearer " + userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedBy.id").value(userA.getId().toString()))
                .andExpect(jsonPath("$.completedAt").isNotEmpty());

        // Subsequent PATCH, complete, or cancel on COMPLETED follow-up returns 409 Conflict
        mockMvc.perform(patch("/api/v1/follow-ups/" + followUpId)
                        .header("Authorization", "Bearer " + adminAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "Should fail" }
                                """))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/v1/follow-ups/" + followUpId + "/complete")
                        .header("Authorization", "Bearer " + adminAToken))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/v1/follow-ups/" + followUpId + "/cancel")
                        .header("Authorization", "Bearer " + adminAToken))
                .andExpect(status().isConflict());

        // Create second follow-up and cancel it
        String secondBody = mockMvc.perform(post("/api/v1/leads/" + leadId + "/follow-ups")
                        .header("Authorization", "Bearer " + adminAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Backup check-in",
                                  "dueAt": "%s",
                                  "priority": "LOW"
                                }
                                """.formatted(futureDue)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String secondId = JsonPath.read(secondBody, "$.id");

        mockMvc.perform(post("/api/v1/follow-ups/" + secondId + "/cancel")
                        .header("Authorization", "Bearer " + managerAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledBy.id").value(managerA.getId().toString()))
                .andExpect(jsonPath("$.cancelledAt").isNotEmpty());

        mockMvc.perform(post("/api/v1/follow-ups/" + secondId + "/complete")
                        .header("Authorization", "Bearer " + adminAToken))
                .andExpect(status().isConflict());
    }

    @Test
    void workQueueFilteringOverdueFlagAndTenantIsolation() throws Exception {
        String leadId = createLead(adminAToken, "Divya Krishnan");
        Instant pastTwoHours = Instant.now().minus(2, ChronoUnit.HOURS);
        Instant pastThreeHours = Instant.now().minus(3, ChronoUnit.HOURS);
        Instant futureTwoDays = Instant.now().plus(2, ChronoUnit.DAYS);

        // 1. Overdue PENDING follow-up assigned to userA
        String overdueBody = mockMvc.perform(post("/api/v1/leads/" + leadId + "/follow-ups")
                        .header("Authorization", "Bearer " + adminAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Overdue callback",
                                  "dueAt": "%s",
                                  "priority": "HIGH",
                                  "assignedTo": "%s"
                                }
                                """.formatted(pastTwoHours, userA.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.overdue").value(true))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String overdueId = JsonPath.read(overdueBody, "$.id");

        // 2. Upcoming PENDING follow-up assigned to adminA
        mockMvc.perform(post("/api/v1/leads/" + leadId + "/follow-ups")
                        .header("Authorization", "Bearer " + adminAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Upcoming quarterly review",
                                  "dueAt": "%s",
                                  "priority": "LOW",
                                  "assignedTo": "%s"
                                }
                                """.formatted(futureTwoDays, adminA.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.overdue").value(false));

        // 3. Past-due but COMPLETED follow-up (must NOT count as overdue)
        String completedBody = mockMvc.perform(post("/api/v1/leads/" + leadId + "/follow-ups")
                        .header("Authorization", "Bearer " + adminAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Already finished call",
                                  "dueAt": "%s",
                                  "priority": "MEDIUM"
                                }
                                """.formatted(pastThreeHours)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String completedId = JsonPath.read(completedBody, "$.id");

        mockMvc.perform(post("/api/v1/follow-ups/" + completedId + "/complete")
                        .header("Authorization", "Bearer " + adminAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overdue").value(false));

        // overdueOnly=true returns strictly PENDING past-due items
        mockMvc.perform(get("/api/v1/follow-ups?overdueOnly=true")
                        .header("Authorization", "Bearer " + adminAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(overdueId))
                .andExpect(jsonPath("$.content[0].overdue").value(true));

        // Combined filter on lead-scoped list
        mockMvc.perform(get("/api/v1/leads/" + leadId + "/follow-ups?status=PENDING&assignedTo=" + userA.getId())
                        .header("Authorization", "Bearer " + adminAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Overdue callback"));

        // Reversed date range returns 400
        mockMvc.perform(get("/api/v1/follow-ups")
                        .param("dueAfter", futureTwoDays.toString())
                        .param("dueBefore", pastTwoHours.toString())
                        .header("Authorization", "Bearer " + adminAToken))
                .andExpect(status().isBadRequest());

        // Tenant B sees 0 follow-ups in work queue and 404 on direct ID lookup
        mockMvc.perform(get("/api/v1/follow-ups")
                        .header("Authorization", "Bearer " + adminBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(get("/api/v1/follow-ups/" + overdueId)
                        .header("Authorization", "Bearer " + adminBToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void followUpAssignmentEnforcesRbacAndTenantValidation() throws Exception {
        String leadId = createLead(adminAToken, "Siddharth Joshi");
        Instant dueAt = Instant.now().plus(1, ChronoUnit.DAYS);

        // Regular USER cannot assign follow-up to another user -> 403
        mockMvc.perform(post("/api/v1/leads/" + leadId + "/follow-ups")
                        .header("Authorization", "Bearer " + userAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Delegate to admin",
                                  "dueAt": "%s",
                                  "priority": "MEDIUM",
                                  "assignedTo": "%s"
                                }
                                """.formatted(dueAt, adminA.getId())))
                .andExpect(status().isForbidden());

        // Regular USER can assign follow-up to self -> 201
        String selfBody = mockMvc.perform(post("/api/v1/leads/" + leadId + "/follow-ups")
                        .header("Authorization", "Bearer " + userAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Self-assigned check-in",
                                  "dueAt": "%s",
                                  "priority": "MEDIUM",
                                  "assignedTo": "%s"
                                }
                                """.formatted(dueAt, userA.getId())))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String followUpId = JsonPath.read(selfBody, "$.id");

        // MANAGER can reassign to another active user in same tenant -> 200
        mockMvc.perform(patch("/api/v1/follow-ups/" + followUpId)
                        .header("Authorization", "Bearer " + managerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "assignedTo": "%s"
                                }
                                """.formatted(adminA.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedTo.id").value(adminA.getId().toString()));

        // Cross-tenant assignee -> 400
        mockMvc.perform(patch("/api/v1/follow-ups/" + followUpId)
                        .header("Authorization", "Bearer " + adminAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "assignedTo": "%s"
                                }
                                """.formatted(adminB.getId())))
                .andExpect(status().isBadRequest());

        // Inactive same-tenant assignee -> 400
        mockMvc.perform(patch("/api/v1/follow-ups/" + followUpId)
                        .header("Authorization", "Bearer " + adminAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "assignedTo": "%s"
                                }
                                """.formatted(inactiveUserA.getId())))
                .andExpect(status().isBadRequest());
    }
}