package com.makiasake.ai.gateway.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ChatMessage(
    @NotBlank String role,
    @NotNull String content) {
}
