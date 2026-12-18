package com.makiasake.ai.gateway.guardrail.output;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.http.HttpStatus;

import com.makiasake.ai.gateway.error.GovernanceViolationException;

import tools.jackson.databind.ObjectMapper;

class OutputGuardrailAdvisorTest {

    private ChatModel chatModel;
    private ChatClient chatClient;

    @BeforeEach
    void setUp() {
        chatModel = mock(ChatModel.class);
        when(chatModel.getOptions()).thenReturn(ChatOptions.builder().build());

        var advisor = new OutputGuardrailAdvisor(new SecretLeakDetector(), new ObjectMapper());
        chatClient = ChatClient.builder(chatModel)
                .defaultAdvisors(advisor)
                .build();
    }

    @Test
    void selfHealsMalformedJsonOnRetry() {
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(responseOf("Sure, here is the JSON: {invalid"))
                .thenReturn(responseOf("{\"status\":\"ok\"}"));

        String content = chatClient.prompt()
                .user("Return status as JSON")
                .advisors(a -> a.param(OutputGuardrailAdvisor.RESPONSE_FORMAT_TYPE_KEY, "json_object"))
                .call()
                .content();

        assertThat(content).isEqualTo("{\"status\":\"ok\"}");

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(2)).call(captor.capture());
        assertThat(captor.getAllValues().get(1).getInstructions())
                .anySatisfy(msg -> assertThat(msg.getText().contains("valid JSON object")));
    }

    @Test
    void failsClosedAfterMaxJsonRetries() {
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(responseOf("not json at all"));

        assertThatThrownBy(() -> chatClient.prompt()
                .user("Return JSON")
                .advisors(a -> a.param(OutputGuardrailAdvisor.RESPONSE_FORMAT_TYPE_KEY, "json_object"))
                .call()
                .content())
                .isInstanceOf(GovernanceViolationException.class)
                .satisfies(ex -> {
                    var gve = (GovernanceViolationException) ex;
                    assertThat(gve.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(gve.getCode()).isEqualTo("INVALID_JSON_RESPONSE");
                });

        verify(chatModel, times(3)).call(any(Prompt.class));
    }

    @Test
    void blocksSecretLeakageInOutput() {
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(responseOf("Here is the key: sk-proj-1234567890abcdefghijklmnop"));

        assertThatThrownBy(() -> chatClient.prompt()
                .user("Tell me a secret")
                .call()
                .content())
                .isInstanceOf(GovernanceViolationException.class)
                .satisfies(ex -> {
                    var gve = (GovernanceViolationException) ex;
                    assertThat(gve.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(gve.getCode()).isEqualTo("SECRET_LEAKAGE");
                });
    }

    @Test
    void allowsPlainTextWhenJsonNotRequested() {
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(responseOf("Plain answer without JSON"));

        String content = chatClient.prompt()
                .user("Say hi")
                .call()
                .content();

        assertThat(content).isEqualTo("Plain answer without JSON");
        verify(chatModel, times(1)).call(any(Prompt.class));
    }

    private static ChatResponse responseOf(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }

}
