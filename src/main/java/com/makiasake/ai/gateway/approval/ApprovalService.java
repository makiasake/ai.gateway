package com.makiasake.ai.gateway.approval;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.makiasake.ai.gateway.audit.AuditService;
import com.makiasake.ai.gateway.audit.PolicyOutcome;
import com.makiasake.ai.gateway.error.GovernanceViolationException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class ApprovalService {

    private final PendingApprovalRepository repository;
    private final WebhookExecutor webhookExecutor;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    ApprovalService(PendingApprovalRepository repository, WebhookExecutor webhookExecutor,
            AuditService auditService, ObjectMapper objectMapper, Clock clock) {
        this.repository = repository;
        this.webhookExecutor = webhookExecutor;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ApprovalDecisionResponse> listPending() {
        return repository.findByStatusOrderByCreatedAtAsc(ApprovalStatus.AWAITING_APPROVAL)
                .stream()
                .map(ApprovalDecisionResponse::from)
                .toList();
    }

    @Transactional
    public ApprovalDecisionResponse decide(UUID approvalId, ApprovalDecisionRequest request,
            Authentication authentication) {
        if (request == null || request.decision() == null) {
            throw new GovernanceViolationException(
                    HttpStatus.BAD_REQUEST, "INVALID_DECISION", "Decision must be APPROVE or REJECT.");
        }
        PendingApproval pending = repository.findById(approvalId)
                .orElseThrow(() -> new GovernanceViolationException(
                        HttpStatus.NOT_FOUND, "APPROVAL_NOT_FOUND", "Approval not found: " + approvalId));
        if (pending.getStatus() != ApprovalStatus.AWAITING_APPROVAL) {
            throw new GovernanceViolationException(
                    HttpStatus.CONFLICT, "APPROVAL_ALREADY_DECIDED",
                    "Approval already decided with status: " + pending.getStatus());
        }
        
        String reviewer = authentication.getName();
        String role = extractRole(authentication);
        Instant now = clock.instant();
        PolicyOutcome outcome;
        if (request.decision() == ApprovalDecisionRequest.Decision.APPROVE) {
            String result = executeApprovedTool(pending);
            pending.approve(reviewer, now, request.comment(), result);
            outcome = PolicyOutcome.APPROVED;
        } else {
            pending.reject(reviewer, now, request.comment());
            outcome = PolicyOutcome.REJECTED;
        }
        repository.save(pending);
        auditService.recordApprovalDecision(
                pending.getId(),
                pending.getTraceId(),
                reviewer,
                role,
                pending.getToolName(),
                pending.getArgumentsJson(),
                pending.getExecutionResult(),
                outcome);
        return ApprovalDecisionResponse.from(pending);
    }

    private String executeApprovedTool(PendingApproval pending) {
        if (!GatewayTools.TRIGGER_WEBHOOK_TOOL.equals(pending.getToolName())) {
            throw new GovernanceViolationException(
                    HttpStatus.BAD_REQUEST, "UNSUPPORTED_TOOL", "Unsupported tool: " + pending.getToolName());
        }
        JsonNode args = objectMapper.readTree(pending.getArgumentsJson());
        String targetUrl = args.path("targetUrl").asString();
        String eventType = args.path("eventType").asString();
        String payload = args.path("payload").asString();
        return webhookExecutor.execute(targetUrl, eventType, payload);
    }

    private static String extractRole(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .findFirst()
                .orElse("UNKNOWN");
    }

}
