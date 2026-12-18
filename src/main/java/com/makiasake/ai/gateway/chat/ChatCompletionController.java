package com.makiasake.ai.gateway.chat;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.makiasake.ai.gateway.chat.dto.ChatCompletionRequest;
import com.makiasake.ai.gateway.chat.dto.ChatCompletionResponse;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/v1/chat")
class ChatCompletionController {

    static final String TRACE_ID_HEADER = "X-Gateway-Trace-Id";

    private final ChatCompletionService service;

    public ChatCompletionController(ChatCompletionService service) {
        this.service = service;
    }

    @PostMapping(path = "/completions", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ChatCompletionResponse complete(@Valid @RequestBody ChatCompletionRequest request,
            Authentication authentication, HttpServletResponse httpResponse) {

        UUID traceId = UUID.randomUUID();
        httpResponse.setHeader(TRACE_ID_HEADER, traceId.toString());

        if (Boolean.TRUE.equals(request.stream()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "stream=true is not supported yet");

        return service.complete(request, authentication, traceId);
    }
}
