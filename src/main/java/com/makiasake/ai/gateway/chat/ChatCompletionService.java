package com.makiasake.ai.gateway.chat;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import com.makiasake.ai.gateway.chat.dto.ChatCompletionRequest;
import com.makiasake.ai.gateway.chat.dto.ChatCompletionResponse;
import com.makiasake.ai.gateway.chat.dto.Usage;
import com.makiasake.ai.gateway.guardrail.output.OutputGuardrailAdvisor;
import com.makiasake.ai.gateway.security.ModelAccessPolicy;
import com.makiasake.ai.gateway.security.RateLimiter;

@Service
class ChatCompletionService {

    private final ChatClient chatClient;
    private final ChatMessageMapper mapper;
    private final ModelAccessPolicy modelAccessPolicy;
    private final RateLimiter rateLimiter;

    ChatCompletionService(ChatClient chatClient, ChatMessageMapper mapper, ModelAccessPolicy modelAccessPolicy,
            RateLimiter rateLimiter) {
        this.chatClient = chatClient;
        this.mapper = mapper;
        this.modelAccessPolicy = modelAccessPolicy;
        this.rateLimiter = rateLimiter;
    }

    ChatCompletionResponse complete(ChatCompletionRequest request, Authentication authentication) {
        modelAccessPolicy.checkAccess(request.model(), authentication);
        rateLimiter.checkAndConsumeRequest(authentication.getName());

        var promptSpec = chatClient.prompt()
                .messages(mapper.toMessages(request.messages()))
                .options(toOptions(request));

        if (request.responseFormat() != null && request.responseFormat().type() != null)
            promptSpec.advisors(a -> a.param(
                    OutputGuardrailAdvisor.RESPONSE_FORMAT_TYPE_KEY,
                    request.responseFormat().type()));

        ChatResponse response = promptSpec.call().chatResponse();

        Generation result = response.getResult();
        String text = result.getOutput().getText();
        String finishReason = normalize(result.getMetadata().getFinishReason());

        var usage = response.getMetadata().getUsage();
        int prompt = orZero(usage.getPromptTokens());
        int completion = orZero(usage.getCompletionTokens());

        var completionResponse = ChatCompletionResponse.of(request.model(), text, finishReason,
                new Usage(prompt, completion, prompt + completion));
        rateLimiter.recordTokens(authentication.getName(), completionResponse.usage().totalTokens());

        return completionResponse;
    }

    private ChatOptions.Builder<?> toOptions(ChatCompletionRequest request) {
        var options = ChatOptions.builder().model(request.model());
        if (request.temperature() != null)
            options.temperature(request.temperature());
        if (request.maxTokens() != null)
            options.maxTokens(request.maxTokens());
        return options;
    }

    private static String normalize(String finishReason) {
        return finishReason == null ? "stop" : finishReason.toLowerCase();
    }

    private static int orZero(Integer value) {
        return value == null ? 0 : value;
    }
}