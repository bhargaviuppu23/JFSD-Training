package com.example.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.approval.model.ApprovalRequest;
import com.example.approval.model.User;
import com.example.approval.model.enums.RequestStatus;
import com.example.approval.model.enums.Role;
import com.example.approval.repository.RequestRepository;
import com.example.approval.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class ApprovalWorkflowApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private RequestRepository requestRepository;

    private final Map<String, User> userStore = new ConcurrentHashMap<>();
    private final Map<String, ApprovalRequest> requestStore = new ConcurrentHashMap<>();

    private User adminUser;
    private User reviewer1;
    private User reviewer2;
    private User normalUser1;
    private User normalUser2;
    private User inactiveUser;

    @BeforeEach
    void setUp() {
        userStore.clear();
        requestStore.clear();

        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) {
                u.setId(newObjectId());
            }
            userStore.put(u.getId(), u);
            return u;
        });
        when(userRepository.findById(anyString())).thenAnswer(inv -> Optional.ofNullable(userStore.get(inv.getArgument(0))));
        when(userRepository.findAll()).thenAnswer(inv -> new ArrayList<>(userStore.values()));
        when(userRepository.findByEmailIgnoreCase(anyString())).thenAnswer(inv -> {
            String email = inv.getArgument(0);
            return userStore.values().stream()
                    .filter(u -> u.getEmail() != null && u.getEmail().equalsIgnoreCase(email))
                    .findFirst();
        });
        when(userRepository.existsByEmailIgnoreCase(anyString())).thenAnswer(inv -> {
            String email = inv.getArgument(0);
            return userStore.values().stream()
                    .anyMatch(u -> u.getEmail() != null && u.getEmail().equalsIgnoreCase(email));
        });

        when(requestRepository.save(any(ApprovalRequest.class))).thenAnswer(inv -> {
            ApprovalRequest r = inv.getArgument(0);
            if (r.getId() == null) {
                r.setId(newObjectId());
            }
            requestStore.put(r.getId(), r);
            return r;
        });
        when(requestRepository.findById(anyString())).thenAnswer(inv -> Optional.ofNullable(requestStore.get(inv.getArgument(0))));
        when(requestRepository.findAll()).thenAnswer(inv -> new ArrayList<>(requestStore.values()));
        when(requestRepository.findByDeletedFalseOrderByCreatedAtDesc()).thenAnswer(inv ->
                requestStore.values().stream()
                        .filter(r -> !Boolean.TRUE.equals(r.getDeleted()))
                        .sorted(Comparator.comparing(ApprovalRequest::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                        .toList());
        when(requestRepository.findByCreatedByUserIdAndDeletedFalseOrderByCreatedAtDesc(anyString())).thenAnswer(inv -> {
            String uid = inv.getArgument(0);
            return requestStore.values().stream()
                    .filter(r -> !Boolean.TRUE.equals(r.getDeleted()))
                    .filter(r -> r.getCreatedBy() != null && uid.equals(r.getCreatedBy().getUserId()))
                    .sorted(Comparator.comparing(ApprovalRequest::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                    .toList();
        });

        adminUser = seedUser("6744b0a1f1a2b3c4d5e6f001", "Priya Sharma", "admin@approvalflow.test", Role.ADMIN, true);
        reviewer1 = seedUser("6744b0a1f1a2b3c4d5e6f002", "Ravi Kumar", "ravi.reviewer@approvalflow.test", Role.REVIEWER, true);
        reviewer2 = seedUser("6744b0a1f1a2b3c4d5e6f003", "Meena Iyer", "meena.reviewer@approvalflow.test", Role.REVIEWER, true);
        normalUser1 = seedUser("6744b0a1f1a2b3c4d5e6f004", "Asha Nair", "asha@approvalflow.test", Role.USER, true);
        normalUser2 = seedUser("6744b0a1f1a2b3c4d5e6f005", "Karthik Raj", "karthik@approvalflow.test", Role.USER, true);
        inactiveUser = seedUser("6744b0a1f1a2b3c4d5e6f007", "Suresh Babu", "suresh@approvalflow.test", Role.USER, false);
    }

    private User seedUser(String id, String name, String email, Role role, boolean active) {
        User u = new User();
        u.setId(id);
        u.setName(name);
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password@123"));
        u.setRole(role);
        u.setActive(active);
        u.setActiveRequestCount(0);
        u.setCreatedAt(Instant.now());
        u.setUpdatedAt(Instant.now());
        u.setVersion(0L);
        userStore.put(id, u);
        return u;
    }

    private String newObjectId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 24);
    }

    private Cookie fetchCsrfCookie() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.headerName").value("X-XSRF-TOKEN"))
                .andReturn();
        Cookie xsrf = result.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrf).isNotNull();
        return xsrf;
    }

    private record AuthSession(Cookie accessToken, Cookie xsrf) {}

    private AuthSession loginAs(String email) throws Exception {
        Cookie xsrf = fetchCsrfCookie();
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"Password@123"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.user.email").value(email))
                .andExpect(jsonPath("$.data.token").doesNotExist())
                .andExpect(jsonPath("$.data.user.passwordHash").doesNotExist())
                .andReturn();

        Cookie accessToken = res.getResponse().getCookie("accessToken");
        assertThat(accessToken).isNotNull();
        assertThat(accessToken.isHttpOnly()).isTrue();
        assertThat(accessToken.getValue()).isNotBlank();
        return new AuthSession(accessToken, xsrf);
    }

    @Test
    void registerSuccessAndDuplicateConflictAndValidationErrors() throws Exception {
        Cookie xsrf = fetchCsrfCookie();

        // Validation failure
        mockMvc.perform(post("/api/auth/register")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"","email":"not-an-email","password":"123"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());

        // Successful registration
        mockMvc.perform(post("/api/auth/register")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"New Joiner","email":"new.user@approvalflow.test","password":"Password@123"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.role").value("USER"))
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist());

        // Duplicate registration -> 409 Conflict
        mockMvc.perform(post("/api/auth/register")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Dup","email":"new.user@approvalflow.test","password":"Password@123"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void loginFailuresAndCsrfAndJwtProtection() throws Exception {
        Cookie xsrf = fetchCsrfCookie();

        // Missing CSRF header -> 403
        mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"asha@approvalflow.test","password":"Password@123"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // Invalid credentials -> 401
        mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"asha@approvalflow.test","password":"WrongPassword"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        // Inactive user login -> 401
        mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"suresh@approvalflow.test","password":"Password@123"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("User account is inactive"));

        // Protected endpoint without cookie -> 401
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());

        // Authenticated /api/auth/me works and logout clears cookie
        AuthSession session = loginAs("asha@approvalflow.test");
        mockMvc.perform(get("/api/auth/me").cookie(session.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("asha@approvalflow.test"));

        MvcResult logoutRes = mockMvc.perform(post("/api/auth/logout")
                        .cookie(session.accessToken(), session.xsrf())
                        .header("X-XSRF-TOKEN", session.xsrf().getValue()))
                .andExpect(status().isOk())
                .andReturn();
        Cookie cleared = logoutRes.getResponse().getCookie("accessToken");
        assertThat(cleared).isNotNull();
        assertThat(cleared.getMaxAge()).isZero();
    }

    @Test
    void adminUserManagementAndSelfRoleChangeBlocked() throws Exception {
        AuthSession userSession = loginAs("asha@approvalflow.test");
        AuthSession adminSession = loginAs("admin@approvalflow.test");

        // USER cannot list users
        mockMvc.perform(get("/api/users").cookie(userSession.accessToken()))
                .andExpect(status().isForbidden());

        // ADMIN can list, view, deactivate, activate, and change role of another user
        mockMvc.perform(get("/api/users?role=USER").cookie(adminSession.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3));

        mockMvc.perform(get("/api/users/" + normalUser1.getId()).cookie(adminSession.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Asha Nair"));

        mockMvc.perform(patch("/api/users/" + normalUser2.getId() + "/deactivate")
                        .cookie(adminSession.accessToken(), adminSession.xsrf())
                        .header("X-XSRF-TOKEN", adminSession.xsrf().getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false));

        mockMvc.perform(patch("/api/users/" + normalUser2.getId() + "/activate")
                        .cookie(adminSession.accessToken(), adminSession.xsrf())
                        .header("X-XSRF-TOKEN", adminSession.xsrf().getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(true));

        mockMvc.perform(patch("/api/users/" + normalUser2.getId() + "/role")
                        .cookie(adminSession.accessToken(), adminSession.xsrf())
                        .header("X-XSRF-TOKEN", adminSession.xsrf().getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role":"REVIEWER"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("REVIEWER"));

        // ADMIN cannot change own role -> 403
        mockMvc.perform(patch("/api/users/" + adminUser.getId() + "/role")
                        .cookie(adminSession.accessToken(), adminSession.xsrf())
                        .header("X-XSRF-TOKEN", adminSession.xsrf().getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role":"USER"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void fullApprovalWorkflowLifecycleAndAccessControl() throws Exception {
        AuthSession asha = loginAs("asha@approvalflow.test");
        AuthSession karthik = loginAs("karthik@approvalflow.test");
        AuthSession ravi = loginAs("ravi.reviewer@approvalflow.test");
        AuthSession meena = loginAs("meena.reviewer@approvalflow.test");
        AuthSession admin = loginAs("admin@approvalflow.test");

        // 1. Asha creates a DRAFT request
        MvcResult createRes = mockMvc.perform(post("/api/requests")
                        .cookie(asha.accessToken(), asha.xsrf())
                        .header("X-XSRF-TOKEN", asha.xsrf().getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"New MacBook","description":"Laptop for backend work","category":"IT","priority":"HIGH"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.requestNo").value(org.hamcrest.Matchers.startsWith("REQ-")))
                .andExpect(jsonPath("$.data.history.length()").value(1))
                .andReturn();

        JsonNode createdJson = objectMapper.readTree(createRes.getResponse().getContentAsString());
        String requestId = createdJson.path("data").path("id").asText();

        // Karthik cannot view or update Asha's request -> 403
        mockMvc.perform(get("/api/requests/" + requestId).cookie(karthik.accessToken()))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/requests/" + requestId)
                        .cookie(karthik.accessToken(), karthik.xsrf())
                        .header("X-XSRF-TOKEN", karthik.xsrf().getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Hijack","description":"Nope","category":"IT","priority":"LOW"}
                                """))
                .andExpect(status().isForbidden());

        // 2. Asha updates her DRAFT request
        mockMvc.perform(put("/api/requests/" + requestId)
                        .cookie(asha.accessToken(), asha.xsrf())
                        .header("X-XSRF-TOKEN", asha.xsrf().getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"New MacBook Pro","description":"16-inch laptop for backend work","category":"IT","priority":"URGENT"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("New MacBook Pro"))
                .andExpect(jsonPath("$.data.history.length()").value(2));

        // 3. Asha submits DRAFT -> PENDING with 3-day SLA
        mockMvc.perform(patch("/api/requests/" + requestId + "/submit")
                        .cookie(asha.accessToken(), asha.xsrf())
                        .header("X-XSRF-TOKEN", asha.xsrf().getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.sla.dueAt").exists())
                .andExpect(jsonPath("$.data.history.length()").value(3));

        // 4. Asha cannot approve; non-admin cannot assign
        mockMvc.perform(patch("/api/requests/" + requestId + "/approve")
                        .cookie(asha.accessToken(), asha.xsrf())
                        .header("X-XSRF-TOKEN", asha.xsrf().getValue()))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/requests/" + requestId + "/assign")
                        .cookie(ravi.accessToken(), ravi.xsrf())
                        .header("X-XSRF-TOKEN", ravi.xsrf().getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reviewerId":"%s"}
                                """.formatted(reviewer1.getId())))
                .andExpect(status().isForbidden());

        // 5. ADMIN assigns Ravi (REVIEWER)
        mockMvc.perform(patch("/api/requests/" + requestId + "/assign")
                        .cookie(admin.accessToken(), admin.xsrf())
                        .header("X-XSRF-TOKEN", admin.xsrf().getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reviewerId":"%s"}
                                """.formatted(reviewer1.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assignedReviewer.userId").value(reviewer1.getId()))
                .andExpect(jsonPath("$.data.history.length()").value(4));

        // Unassigned reviewer Meena cannot approve when Ravi is assigned -> 403
        mockMvc.perform(patch("/api/requests/" + requestId + "/approve")
                        .cookie(meena.accessToken(), meena.xsrf())
                        .header("X-XSRF-TOKEN", meena.xsrf().getValue()))
                .andExpect(status().isForbidden());

        // 6. Assigned reviewer Ravi approves
        mockMvc.perform(patch("/api/requests/" + requestId + "/approve")
                        .cookie(ravi.accessToken(), ravi.xsrf())
                        .header("X-XSRF-TOKEN", ravi.xsrf().getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"Approved for Q4 onboarding"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.decision.outcome").value("APPROVED"))
                .andExpect(jsonPath("$.data.history.length()").value(5));

        // 7. ADMIN closes APPROVED request
        mockMvc.perform(patch("/api/requests/" + requestId + "/close")
                        .cookie(admin.accessToken(), admin.xsrf())
                        .header("X-XSRF-TOKEN", admin.xsrf().getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"))
                .andExpect(jsonPath("$.data.history.length()").value(6));

        // 8. ADMIN archives CLOSED request; second archive -> 409
        mockMvc.perform(patch("/api/requests/" + requestId + "/archive")
                        .cookie(admin.accessToken(), admin.xsrf())
                        .header("X-XSRF-TOKEN", admin.xsrf().getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.archived").value(true))
                .andExpect(jsonPath("$.data.history.length()").value(7));

        mockMvc.perform(patch("/api/requests/" + requestId + "/archive")
                        .cookie(admin.accessToken(), admin.xsrf())
                        .header("X-XSRF-TOKEN", admin.xsrf().getValue()))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectionEscalationSoftDeleteAndOpenApiDocs() throws Exception {
        AuthSession asha = loginAs("asha@approvalflow.test");
        AuthSession ravi = loginAs("ravi.reviewer@approvalflow.test");
        AuthSession admin = loginAs("admin@approvalflow.test");

        // Create and soft-delete a DRAFT
        MvcResult draftRes = mockMvc.perform(post("/api/requests")
                        .cookie(asha.accessToken(), asha.xsrf())
                        .header("X-XSRF-TOKEN", asha.xsrf().getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Temp Draft","description":"To be deleted","category":"OTHER","priority":"LOW"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String draftId = objectMapper.readTree(draftRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        mockMvc.perform(delete("/api/requests/" + draftId)
                        .cookie(asha.accessToken(), asha.xsrf())
                        .header("X-XSRF-TOKEN", asha.xsrf().getValue()))
                .andExpect(status().isOk());

        // Soft-deleted request returns 404 and is excluded from listings
        mockMvc.perform(get("/api/requests/" + draftId).cookie(admin.accessToken()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/requests").cookie(admin.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));

        // Create & submit a request for escalation + rejection
        MvcResult escRes = mockMvc.perform(post("/api/requests")
                        .cookie(asha.accessToken(), asha.xsrf())
                        .header("X-XSRF-TOKEN", asha.xsrf().getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Urgent Expense","description":"Travel claim","category":"FINANCE","priority":"URGENT"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String escId = objectMapper.readTree(escRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        mockMvc.perform(patch("/api/requests/" + escId + "/submit")
                        .cookie(asha.accessToken(), asha.xsrf())
                        .header("X-XSRF-TOKEN", asha.xsrf().getValue()))
                .andExpect(status().isOk());

        // Non-overdue escalation -> 400
        mockMvc.perform(patch("/api/requests/" + escId + "/escalate")
                        .cookie(ravi.accessToken(), ravi.xsrf())
                        .header("X-XSRF-TOKEN", ravi.xsrf().getValue()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("SLA deadline has not passed"));

        // Make SLA overdue and escalate
        ApprovalRequest stored = requestStore.get(escId);
        stored.getSla().setDueAt(Instant.now().minus(Duration.ofHours(2)));

        mockMvc.perform(patch("/api/requests/" + escId + "/escalate")
                        .cookie(ravi.accessToken(), ravi.xsrf())
                        .header("X-XSRF-TOKEN", ravi.xsrf().getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ESCALATED"))
                .andExpect(jsonPath("$.data.sla.breached").value(true));

        // Reject escalated request
        mockMvc.perform(patch("/api/requests/" + escId + "/reject")
                        .cookie(ravi.accessToken(), ravi.xsrf())
                        .header("X-XSRF-TOKEN", ravi.xsrf().getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"Missing receipt"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.decision.outcome").value("REJECTED"));

        // Verify OpenAPI JSON endpoint is accessible
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").exists())
                .andExpect(jsonPath("$.paths['/api/requests']").exists());
    }
}
