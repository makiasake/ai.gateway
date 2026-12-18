package com.makiasake.ai.gateway.chat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.makiasake.ai.gateway.approval.GatewayTools;
import com.makiasake.ai.gateway.audit.AuditService;
import com.makiasake.ai.gateway.error.GlobalExceptionHandler;

@WebMvcTest(ChatCompletionController.class)
@Import({
        ChatCompletionService.class,
        ChatMessageMapper.class,
        ChatSecurityIntegrationTest.TestConfig.class,
        GlobalExceptionHandler.class
})
@TestPropertySource(properties = {
        "gateway.rate-limit.requests-per-minute=2",
        "gateway.rate-limit.daily-token-limit=100000"
})
public class ChatSecurityIntegrationTest {

    private static final String ENDPOINT = "/v1/chat/completions";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ChatModel chatModel;

    @MockitoBean
    private AuditService auditService;

    @MockitoBean
    private GatewayTools gatewayTools;

    @TestConfiguration
    @ComponentScan("com.makiasake.ai.gateway.security")
    static class TestConfig {
        @Bean
        ChatClient chatClient(ChatModel chatModel) {
            return ChatClient.create(chatModel);
        }
    }

    @Test
    void unauthenticatedCallReturns401() throws Exception {
        mockMvc.perform(post(ENDPOINT)
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody("gemini-2.5-flash")))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(chatModel);
    }

    @Test
    void invalidApiKeyReturns401() throws Exception {
        mockMvc.perform(post(ENDPOINT)
                .header("X-API-Key", "invalid-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody("gemini-2.5-flash")))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(chatModel);
    }

    @Test
    void unauthorizedModelForRoleReturns403() throws Exception {
        mockMvc.perform(post(ENDPOINT)
                .header("X-API-Key", "dev-analyst-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody("gemini-2.5-flash")))
                .andExpect(header().exists(ChatCompletionController.TRACE_ID_HEADER))
                .andExpect(status().isForbidden());

        verifyNoInteractions(chatModel);
    }

    @Test
    void unknownModelReturns400() throws Exception {
        mockMvc.perform(post(ENDPOINT)
                .header("X-API-Key", "dev-analyst-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody("non-existent-model"))).andExpect(status().isBadRequest());

        verifyNoInteractions(chatModel);
    }

    @Test
    void authorizedCallReturns200() throws Exception {
        stubChatResponse("hello from test");

        mockMvc.perform(post(ENDPOINT)
                .header("X-API-Key", "dev-engineer-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody("gemini-2.5-flash")))
                .andExpect(status().isOk())
                .andExpect(header().exists(ChatCompletionController.TRACE_ID_HEADER))
                .andExpect(jsonPath("$.choices[0].message.content").value("hello from test"));
    }

    @Test
    void rateLimitBreachReturns429() throws Exception {
        stubChatResponse("ok");

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post(ENDPOINT)
                    .header("X-API-Key", "dev-admin-key")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody("gemini-2.5-flash")))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(post(ENDPOINT)
                .header("X-API-Key", "dev-admin-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody("gemini-2.5-flash")))
                .andExpect(status().isTooManyRequests());
    }

    private void stubChatResponse(String reply) {
        when(chatModel.getOptions()).thenReturn(ChatOptions.builder().build());
        var response = new ChatResponse(List.of(new Generation(new AssistantMessage(reply))));
        when(chatModel.call(any(Prompt.class))).thenReturn(response);
    }

    private static String requestBody(String model) {
        return """
                {
                  "model": "%s",
                  "messages": [
                    { "role": "user", "content": "ping" }
                  ]
                }
                """.formatted(model);
    }
}
