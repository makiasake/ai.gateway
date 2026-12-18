package com.makiasake.ai.gateway.approval;

import java.time.Instant;
import java.util.UUID;

public record ApprovalDecisionResponse(
        UUID approvalId,
        UUID traceId,
        String toolName,
        ApprovalStatus status,
        String requestedBy,
        String decidedBy,
        Instant decidedAt,
        String decisionComment,
        String executionResult) {

    public static ApprovalDecisionResponse from(PendingApproval approval) {
        return new ApprovalDecisionResponse(
                approval.getId(),
                approval.getTraceId(),
                approval.getToolName(),
                approval.getStatus(),
                approval.getRequestedBy(),
                approval.getDecidedBy(),
                approval.getDecidedAt(),
                approval.getDecisionComment(),
                approval.getExecutionResult());
    }
}
