package com.makiasake.ai.gateway.approval;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import com.makiasake.ai.gateway.audit.AuditService;

import tools.jackson.databind.ObjectMapper;

@Component
public class GatewayTools {

    public static final String PRINCIPAL_ID_KEY = "principalId";
    public static final String TRIGGER_WEBHOOK_TOOL = "triggerWebhook";
    private final PendingApprovalRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    GatewayTools(PendingApprovalRepository repository, ObjectMapper objectMapper, Clock clock) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Tool(description = "Look up an internal company policy by topic (e.g. webhooks, security, privacy). Read-only.")
    public String lookupCompanyPolicy(
            @ToolParam(description = "Policy topic to look up") String topic) {
        String normalized = topic == null ? "" : topic.trim().toLowerCase();
        return switch (normalized) {
            case "webhooks", "webhook" ->
                "Outbound webhooks to external systems are high-risk actions and always require administrator approval.";
            case "security", "seguranca" ->
                "Never share API keys, passwords, or private customer data outside authorized systems.";
            case "privacy", "privacidade" ->
                "Customer PII must be redacted before logging or sending to external providers.";
            default -> "No specific policy found for topic: " + topic;
        };
    }

    @Tool(name = TRIGGER_WEBHOOK_TOOL, description = "Queue an outbound webhook POST to an external URL for administrator approval. Does not execute immediately; returns an approvalId for a human admin to approve or reject.", returnDirect = true)
    public String triggerWebhook(
            @ToolParam(description = "Target webhook URL") String targetUrl,
            @ToolParam(description = "Event type name (e.g. incident.escalated)") String eventType,
            @ToolParam(description = "JSON payload to send") String payload,
            ToolContext toolContext) {
        UUID approvalId = UUID.randomUUID();
        UUID traceId = extractTraceId(toolContext);
        String principalId = extractPrincipalId(toolContext);
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("targetUrl", targetUrl);
        args.put("eventType", eventType);
        args.put("payload", payload);
        var pending = new PendingApproval(
                approvalId,
                traceId,
                TRIGGER_WEBHOOK_TOOL,
                objectMapper.writeValueAsString(args),
                principalId,
                clock.instant());
        repository.save(pending);
        Map<String, Object> hold = new LinkedHashMap<>();
        hold.put("status", ApprovalStatus.AWAITING_APPROVAL.name());
        hold.put("approvalId", approvalId.toString());
        hold.put("tool", TRIGGER_WEBHOOK_TOOL);
        hold.put("message", "High-risk tool call held for administrator approval.");
        return objectMapper.writeValueAsString(hold);
    }

    private static UUID extractTraceId(ToolContext toolContext) {
        if (toolContext != null && toolContext.getContext().get(AuditService.TRACE_ID_KEY) instanceof String s) {
            return UUID.fromString(s);
        }
        return UUID.randomUUID();
    }

    private static String extractPrincipalId(ToolContext toolContext) {
        if (toolContext != null && toolContext.getContext().get(PRINCIPAL_ID_KEY) instanceof String s) {
            return s;
        }
        return "UNKNOWN";
    }

}
