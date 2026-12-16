package com.makiasake.ai.gateway.chat.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ChatCompletionRequest(
    @NotBlank String model,
    @NotEmpty List<@Valid ChatMessage>  messages,
    Double temperature,
    @JsonProperty("max_tokens") Integer maxTokens,
    @JsonProperty("response_format") ResponseFormat responseFormat,
    String user, 
    Boolean stream) {
}
