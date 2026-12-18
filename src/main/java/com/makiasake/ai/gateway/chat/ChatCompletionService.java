package com.makiasake.ai.gateway.chat;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;

import com.makiasake.ai.gateway.approval.GatewayTools;
import com.makiasake.ai.gateway.audit.AuditService;
import com.makiasake.ai.gateway.audit.PolicyOutcome;
import com.makiasake.ai.gateway.chat.dto.ChatCompletionRequest;
import com.makiasake.ai.gateway.chat.dto.ChatCompletionResponse;
import com.makiasake.ai.gateway.chat.dto.Usage;
import com.makiasake.ai.gateway.error.GovernanceViolationException;
import com.makiasake.ai.gateway.guardrail.input.InputGuardrailAdvisor;
import com.makiasake.ai.gateway.guardrail.output.OutputGuardrailAdvisor;
import com.makiasake.ai.gateway.security.ModelAccessPolicy;
import com.makiasake.ai.gateway.security.RateLimiter;

@Service
class ChatCompletionService {

    private final ChatClient chatClient;
    private final ChatMessageMapper mapper;
    private final ModelAccessPolicy modelAccessPolicy;
    private final RateLimiter rateLimiter;
    private final AuditService auditService;
    private final GatewayTools gatewayTools;

    ChatCompletionService(ChatClient chatClient, ChatMessageMapper mapper, ModelAccessPolicy modelAccessPolicy,
            RateLimiter rateLimiter, AuditService auditService, GatewayTools gatewayTools) {
        this.chatClient = chatClient;
        this.mapper = mapper;
        this.modelAccessPolicy = modelAccessPolicy;
        this.rateLimiter = rateLimiter;
        this.auditService = auditService;
        this.gatewayTools = gatewayTools;
    }

    ChatCompletionResponse complete(ChatCompletionRequest request, Authentication authentication, UUID traceId) {

        long startNanos = System.nanoTime();
        String principalId = authentication.getName();
        String role = extractRole(authentication);
        String provider = modelAccessPolicy.resolveProvider(request.model());
        String rawPrompt = serializePrompt(request);

        Set<String> guardrailsTriggered = new LinkedHashSet<>();
        String rawResponse = null;
        String blockCode = null;
        int promptTokens = 0;
        int completionTokens = 0;
        PolicyOutcome outcome = PolicyOutcome.BLOCKED;

        try {

            modelAccessPolicy.checkAccess(request.model(), authentication);
            rateLimiter.checkAndConsumeRequest(authentication.getName());

            var promptSpec = chatClient.prompt()
                    .messages(mapper.toMessages(request.messages()))
                    .options(toOptions(request))
                    .tools(gatewayTools)
                    .toolContext(Map.of(
                            AuditService.TRACE_ID_KEY, traceId.toString(),
                            GatewayTools.PRINCIPAL_ID_KEY, principalId))
                    .advisors(a -> a
                            .param(AuditService.TRACE_ID_KEY, traceId.toString())
                            .param(InputGuardrailAdvisor.GUARDRAILS_TRIGGERED_KEY, guardrailsTriggered));

            if (request.responseFormat() != null && request.responseFormat().type() != null)
                promptSpec.advisors(a -> a.param(
                        OutputGuardrailAdvisor.RESPONSE_FORMAT_TYPE_KEY,
                        request.responseFormat().type()));

            ChatResponse response = promptSpec.call().chatResponse();

            Generation result = response.getResult();
            rawResponse = result.getOutput().getText();
            if (rawResponse != null && rawResponse.contains("\"AWAITING_APPROVAL\"")) {
                guardrailsTriggered.add("HITL_APPROVAL");
                outcome = PolicyOutcome.AWAITING_APPROVAL;
            } else {
                outcome = guardrailsTriggered.isEmpty() ? PolicyOutcome.ALLOWED : PolicyOutcome.MASKED;
            }

            String finishReason = normalize(result.getMetadata().getFinishReason());

            var usage = response.getMetadata().getUsage();
            promptTokens = orZero(usage.getPromptTokens());
            completionTokens = orZero(usage.getCompletionTokens());

            var completionResponse = ChatCompletionResponse.of(request.model(), rawResponse, finishReason,
                    new Usage(promptTokens, completionTokens, promptTokens + completionTokens));
            rateLimiter.recordTokens(authentication.getName(), completionResponse.usage().totalTokens());

            return completionResponse;

        } catch (GovernanceViolationException ex) {
            blockCode = ex.getCode();
            guardrailsTriggered.add(ex.getCode());
            throw ex;
        } finally {
            long latencyMs = (System.nanoTime() - startNanos) / 1_000_000L;
            auditService.record(
                    traceId,
                    principalId,
                    role,
                    request.model(),
                    provider,
                    rawPrompt,
                    rawResponse,
                    guardrailsTriggered,
                    blockCode,
                    promptTokens,
                    completionTokens,
                    latencyMs,
                    outcome);
        }
    }

    private ChatOptions.Builder<?> toOptions(ChatCompletionRequest request) {
        var options = ChatOptions.builder().model(request.model());
        if (request.temperature() != null)
            options.temperature(request.temperature());
        if (request.maxTokens() != null)
            options.maxTokens(request.maxTokens());
        return options;
    }

    private static String extractRole(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .findFirst()
                .orElse("UNKNOWN");
    }

    private static String serializePrompt(ChatCompletionRequest request) {
        return request.messages().stream()
                .map(m -> m.role() + ":" + m.content())
                .collect(Collectors.joining("\n"));
    }

    private static String normalize(String finishReason) {
        return finishReason == null ? "stop" : finishReason.toLowerCase();
    }

    private static int orZero(Integer value) {
        return value == null ? 0 : value;
    }
}