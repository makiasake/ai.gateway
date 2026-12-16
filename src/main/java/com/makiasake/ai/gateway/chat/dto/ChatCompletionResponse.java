package com.makiasake.ai.gateway.chat.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ChatCompletionResponse(
    String id,
    String object,
    long created,
    String model,
    List<Choice> choices,
    Usage usage) {

        public static ChatCompletionResponse of (String model, String content, String finishReason, Usage usage) {
            return new ChatCompletionResponse(
                "chatcmpl-" + UUID.randomUUID(),
                "chat.completion",
                Instant.now().getEpochSecond(),
                model,
                List.of(new Choice(0, new ChatMessage("assistant", content), finishReason)),
                usage
            );
        }
}
