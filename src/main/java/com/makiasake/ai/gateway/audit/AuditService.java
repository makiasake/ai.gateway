package com.makiasake.ai.gateway.audit;

import java.time.Clock;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;

import io.micrometer.core.instrument.MeterRegistry;

@Service
public class AuditService {

    public static final String TRACE_ID_KEY = "traceId";
    private final GovernanceAuditLogRepository repository;
    private final MeterRegistry meterRegistry;
    private final Clock clock;

    AuditService(GovernanceAuditLogRepository repository, MeterRegistry meterRegistry, Clock clock) {
        this.repository = repository;
        this.meterRegistry = meterRegistry;
        this.clock = clock;
    }

    public void record(
            UUID traceId,
            String principalId,
            String role,
            String requestedModel,
            String provider,
            String rawPrompt,
            String rawResponse,
            Set<String> guardrailsTriggered,
            String blockCode,
            int promptTokens,
            int completionTokens,
            long latencyMs,
            PolicyOutcome outcome) {
        String triggeredJoined = String.join(",", guardrailsTriggered);
        var entry = new GovernanceAuditLog(
                traceId,
                clock.instant(),
                principalId,
                role,
                requestedModel,
                provider,
                AuditHasher.sha256(rawPrompt),
                AuditHasher.sha256(rawResponse),
                triggeredJoined,
                promptTokens,
                completionTokens,
                latencyMs,
                outcome);
        repository.save(entry);
        recordMetrics(requestedModel, provider, outcome, guardrailsTriggered, blockCode);
    }

    private void recordMetrics(
            String model,
            String provider,
            PolicyOutcome outcome,
            Set<String> guardrailsTriggered,
            String blockCode) {
        meterRegistry.counter("gateway.requests.total",
                "outcome", outcome.name(),
                "model", model,
                "provider", provider).increment();
        if (outcome == PolicyOutcome.BLOCKED) {
            meterRegistry.counter("gateway.requests.blocked.total",
                    "code", blockCode != null ? blockCode : "UNKNOWN").increment();
        }
        for (String guardrail : guardrailsTriggered) {
            if (guardrail.startsWith("PII_")) {
                meterRegistry.counter("gateway.guardrails.pii_redactions.total",
                        "type", guardrail).increment();
            }
        }
    }

    public void recordApprovalDecision(
            UUID approvalId,
            UUID originalTraceId,
            String reviewerId,
            String role,
            String toolName,
            String argumentsJson,
            String executionResult,
            PolicyOutcome outcome) {
        Set<String> tags = Set.of(
                "HITL_DECISION",
                "APPROVAL_ID:" + approvalId,
                "ORIGINAL_TRACE:" + originalTraceId);
        record(
                UUID.randomUUID(),
                reviewerId,
                role,
                "tool:" + toolName,
                "hitl-gate",
                argumentsJson,
                executionResult,
                tags,
                null,
                0,
                0,
                0L,
                outcome);
    }

}
