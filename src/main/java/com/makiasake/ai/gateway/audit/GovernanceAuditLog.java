package com.makiasake.ai.gateway.audit;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "governance_audit_log")
public class GovernanceAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "trace_id", nullable = false, unique = true, updatable = false)
    private UUID traceId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "principal_id", nullable = false, length = 128, updatable = false)
    private String principalId;

    @Column(name = "role", nullable = false, length = 64, updatable = false)
    private String role;

    @Column(name = "requested_model", nullable = false, length = 128, updatable = false)
    private String requestedModel;

    @Column(name = "provider", nullable = false, length = 64, updatable = false)
    private String provider;

    @Column(name = "prompt_sha256", nullable = false, length = 64, updatable = false)
    private String promptSha256;

    @Column(name = "response_sha256", length = 64, updatable = false)
    private String responseSha256;

    @Column(name = "guardrails_triggered", nullable = false, columnDefinition = "TEXT", updatable = false)
    private String guardrailsTriggered;

    @Column(name = "prompt_tokens", nullable = false, updatable = false)
    private int promptTokens;

    @Column(name = "completion_tokens", nullable = false, updatable = false)
    private int completionTokens;

    @Column(name = "latency_ms", nullable = false, updatable = false)
    private long latencyMs;

    @Enumerated(EnumType.STRING)
    @Column(name = "policy_outcome", nullable = false, length = 32, updatable = false)
    private PolicyOutcome policyOutcome;

    protected GovernanceAuditLog() {
    }

    public GovernanceAuditLog(UUID traceId, Instant createdAt, String principalId, String role,
            String requestedModel, String provider, String promptSha256, String responseSha256,
            String guardrailsTriggered, int promptTokens, int completionTokens, long latencyMs,
            PolicyOutcome policyOutcome) {
        this.traceId = traceId;
        this.createdAt = createdAt;
        this.principalId = principalId;
        this.role = role;
        this.requestedModel = requestedModel;
        this.provider = provider;
        this.promptSha256 = promptSha256;
        this.responseSha256 = responseSha256;
        this.guardrailsTriggered = guardrailsTriggered;
        this.promptTokens = promptTokens;
        this.completionTokens = completionTokens;
        this.latencyMs = latencyMs;
        this.policyOutcome = policyOutcome;
    }

    public Long getId() { return id; }
    public UUID getTraceId() { return traceId; }
    public Instant getCreatedAt() { return createdAt; }
    public String getPrincipalId() { return principalId;}
    public String getRole() { return role; }
    public String getRequestedModel() { return requestedModel; }
    public String getProvider() { return provider; }
    public String getPromptSha256() { return promptSha256;}
    public String getResponseSha256() { return responseSha256; }
    public String getGuardrailsTriggered() { return guardrailsTriggered; }
    public int getPromptTokens() { return promptTokens; }
    public int getCompletionTokens() { return completionTokens; }
    public long getLatencyMs() { return latencyMs; }
    public PolicyOutcome getPolicyOutcome() { return policyOutcome; }

}
