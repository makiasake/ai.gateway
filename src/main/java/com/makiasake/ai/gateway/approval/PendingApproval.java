package com.makiasake.ai.gateway.approval;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "pending_approvals")
public class PendingApproval {

    @Id
    private UUID id;

    @Column(name = "trace_id", nullable = false, updatable = false)
    private UUID traceId;

    @Column(name = "tool_name", nullable = false, updatable = false, length = 128)
    private String toolName;

    @Column(name = "arguments_json", nullable = false, updatable = false, columnDefinition = "TEXT")
    private String argumentsJson;

    @Column(name = "requested_by", nullable = false, updatable = false, length = 128)
    private String requestedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)

    private ApprovalStatus status;
    @Column(name = "created_at", nullable = false, updatable = false)

    private Instant createdAt;
    @Column(name = "decided_by", length = 128)

    private String decidedBy;
    @Column(name = "decided_at")

    private Instant decidedAt;
    @Column(name = "decision_comment", columnDefinition = "TEXT")

    private String decisionComment;
    @Column(name = "execution_result", columnDefinition = "TEXT")

    private String executionResult;

    protected PendingApproval() {
    }

    public PendingApproval(UUID id, UUID traceId, String toolName, String argumentsJson,
            String requestedBy, Instant createdAt) {
        this.id = id;
        this.traceId = traceId;
        this.toolName = toolName;
        this.argumentsJson = argumentsJson;
        this.requestedBy = requestedBy;
        this.status = ApprovalStatus.AWAITING_APPROVAL;
        this.createdAt = createdAt;
    }

    public void approve(String reviewer, Instant decidedAt, String comment, String executionResult) {
        this.status = ApprovalStatus.APPROVED;
        this.decidedBy = reviewer;
        this.decidedAt = decidedAt;
        this.decisionComment = comment;
        this.executionResult = executionResult;
    }

    public void reject(String reviewer, Instant decidedAt, String comment) {
        this.status = ApprovalStatus.REJECTED;
        this.decidedBy = reviewer;
        this.decidedAt = decidedAt;
        this.decisionComment = comment;
    }

    public UUID getId() { return id; }
    public UUID getTraceId() { return traceId; }
    public String getToolName() { return toolName; }
    public String getArgumentsJson() { return argumentsJson; }
    public String getRequestedBy() { return requestedBy; }
    public ApprovalStatus getStatus() { return status;}
    public Instant getCreatedAt() { return createdAt; }
    public String getDecidedBy() { return decidedBy; }
    public Instant getDecidedAt() { return decidedAt; }
    public String getDecisionComment() { return decisionComment; }
    public String getExecutionResult() { return executionResult; }
}
