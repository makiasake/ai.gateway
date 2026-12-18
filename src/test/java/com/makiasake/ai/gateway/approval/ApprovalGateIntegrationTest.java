package com.makiasake.ai.gateway.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.makiasake.ai.gateway.audit.AuditService;
import com.makiasake.ai.gateway.audit.PolicyOutcome;
import com.makiasake.ai.gateway.error.GlobalExceptionHandler;

import tools.jackson.databind.ObjectMapper;

@WebMvcTest(ApprovalController.class)
@Import({
        ApprovalService.class,
        GatewayTools.class,
        ApprovalGateIntegrationTest.TestConfig.class,
        GlobalExceptionHandler.class
})
@TestPropertySource(properties = {
        "gateway.security.api-keys[0].key=test-user-key",
        "gateway.security.api-keys[0].principal-id=alice",
        "gateway.security.api-keys[0].roles[0]=ROLE_USER",
        "gateway.security.api-keys[1].key=test-admin-key",
        "gateway.security.api-keys[1].principal-id=boss",
        "gateway.security.api-keys[1].roles[0]=ROLE_ADMIN"
})
class ApprovalGateIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private GatewayTools gatewayTools;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private PendingApprovalRepository repository;

    @MockitoBean
    private WebhookExecutor webhookExecutor;

    @MockitoBean
    private AuditService auditService;

    private final Map<UUID, PendingApproval> store = new ConcurrentHashMap<>();

    @TestConfiguration
    @ComponentScan("com.makiasake.ai.gateway.security")
    static class TestConfig {
    }

    @BeforeEach
    void setUp() {
        store.clear();
        when(repository.save(any(PendingApproval.class))).thenAnswer(inv -> {
            PendingApproval p = inv.getArgument(0);
            store.put(p.getId(), p);
            return p;
        });
        when(repository.findById(any(UUID.class)))
                .thenAnswer(inv -> Optional.ofNullable(store.get(inv.getArgument(0))));
    }

    @Test
    void webhookCannotExecuteUntilAdminApproves() throws Exception {
        UUID traceId = UUID.randomUUID();
        var ctx = new ToolContext(Map.of(
                AuditService.TRACE_ID_KEY, traceId.toString(),
                GatewayTools.PRINCIPAL_ID_KEY, "alice"));

        String holdJson = gatewayTools.triggerWebhook(
                "https://hooks.example.com/alerts", "incident.escalated", "{\"sev\":\"high\"}", ctx);

        var holdNode = objectMapper.readTree(holdJson);
        assertThat(holdNode.path("status").asString()).isEqualTo("AWAITING_APPROVAL");
        UUID approvalId = UUID.fromString(holdNode.path("approvalId").asString());

        // 1. Ainda não executou
        verifyNoInteractions(webhookExecutor);

        // 2. ROLE_USER recebe 403
        mockMvc.perform(post("/v1/governance/approvals/{id}/decision", approvalId)
                .header("X-API-Key", "test-user-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"APPROVE\",\"comment\":\"trying myself\"}"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(webhookExecutor);

        // 3. ROLE_ADMIN aprova -> executa exatamente uma vez e audita
        when(webhookExecutor.execute("https://hooks.example.com/alerts", "incident.escalated", "{\"sev\":\"high\"}"))
                .thenReturn("Webhook dispatched");

        mockMvc.perform(post("/v1/governance/approvals/{id}/decision", approvalId)
                .header("X-API-Key", "test-admin-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"APPROVE\",\"comment\":\"verified\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.decidedBy").value("boss"))
                .andExpect(jsonPath("$.executionResult").value("Webhook dispatched"));

        verify(webhookExecutor, times(1))
                .execute("https://hooks.example.com/alerts", "incident.escalated", "{\"sev\":\"high\"}");
        verify(auditService).recordApprovalDecision(
                eq(approvalId), eq(traceId), eq("boss"), eq("ROLE_ADMIN"),
                eq("triggerWebhook"), any(), eq("Webhook dispatched"), eq(PolicyOutcome.APPROVED));

        // 4. Segunda tentativa -> 409 Conflict
        mockMvc.perform(post("/v1/governance/approvals/{id}/decision", approvalId)
                .header("X-API-Key", "test-admin-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"APPROVE\",\"comment\":\"duplicate\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("APPROVAL_ALREADY_DECIDED"));
    }

    @Test
    void adminCanRejectWithoutExecutingWebhook() throws Exception {
        UUID traceId = UUID.randomUUID();
        var ctx = new ToolContext(Map.of(
                AuditService.TRACE_ID_KEY, traceId.toString(),
                GatewayTools.PRINCIPAL_ID_KEY, "alice"));

        String holdJson = gatewayTools.triggerWebhook(
                "https://hooks.example.com/alerts", "incident.escalated", "{}", ctx);
        UUID approvalId = UUID.fromString(objectMapper.readTree(holdJson).path("approvalId").asString());

        mockMvc.perform(post("/v1/governance/approvals/{id}/decision", approvalId)
                .header("X-API-Key", "test-admin-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"REJECT\",\"comment\":\"not authorized\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.decidedBy").value("boss"));

        verifyNoInteractions(webhookExecutor);
        verify(auditService).recordApprovalDecision(
                eq(approvalId), eq(traceId), eq("boss"), eq("ROLE_ADMIN"),
                eq("triggerWebhook"), any(), eq(null), eq(PolicyOutcome.REJECTED));
    }
}