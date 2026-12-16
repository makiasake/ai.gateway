package com.makiasake.ai.gateway.chat.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record Choice(
    int index,
    ChatMessage message,
    @JsonProperty("finish_reason") String finishReason) {
}
