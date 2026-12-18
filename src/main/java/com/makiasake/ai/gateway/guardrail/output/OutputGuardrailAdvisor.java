package com.makiasake.ai.gateway.guardrail.output;

import java.util.ArrayList;
import java.util.List;

import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.makiasake.ai.gateway.error.GovernanceViolationException;

@Component
public class OutputGuardrailAdvisor implements CallAdvisor {

    public static final String RESPONSE_FORMAT_TYPE_KEY = "responseFormatType";
    private static final int MAX_JSON_RETRIES = 2;
    private static final String JSON_CORRECTION_INSTRUCTION = "Your previous response was not a valid JSON object. Return ONLY a valid JSON object, with no markdown fences or extra text.";

    private final SecretLeakDetector secretLeakDetector;
    private final ObjectMapper objectMapper;

    OutputGuardrailAdvisor(SecretLeakDetector secretLeakDetector, ObjectMapper objectMapper) {
        this.secretLeakDetector = secretLeakDetector;
        this.objectMapper = objectMapper;
    }

    @Override
    public String getName() {
        return getClass().getSimpleName();
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 10;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        ChatClientRequest currentRequest = request;
        ChatClientResponse response = chain.copy(this).nextCall(currentRequest);

        boolean requireJsonObject = "json_object".equalsIgnoreCase(
                String.valueOf(request.context().get(RESPONSE_FORMAT_TYPE_KEY)));

        if (requireJsonObject) {
            int retries = 0;
            while (!isValidJsonObject(extractText(response))) {
                if (retries >= MAX_JSON_RETRIES)
                    throw new GovernanceViolationException(HttpStatus.BAD_GATEWAY, "INVALID_JSON_RESPONSE",
                            "Model failed to return a valid JSON object after " + MAX_JSON_RETRIES + " retries");

                retries++;
                currentRequest = appendCorrection(currentRequest, extractText(response));
                response = chain.copy(this).nextCall(currentRequest);
            }
        }

        secretLeakDetector.check(extractText(response));
        return response;
    }

    private ChatClientRequest appendCorrection(ChatClientRequest request, String invalidOutput) {
        Prompt original = request.prompt();
        List<Message> messages = new ArrayList<>(original.getInstructions());
        if (invalidOutput != null && !invalidOutput.isBlank())
            messages.add(new AssistantMessage(invalidOutput));

        messages.add(new UserMessage(JSON_CORRECTION_INSTRUCTION));
        return request.mutate()
                .prompt(new Prompt(messages, original.getOptions()))
                .build();
    }

    private boolean isValidJsonObject(String text) {
        if (text == null || text.isBlank())
            return false;

        try {
            JsonNode node = objectMapper.readTree(text);
            return node != null && node.isObject();
        } catch (JacksonException ex) {
            return false;
        }

    }

    private static String extractText(ChatClientResponse response) {
        if (response == null || response.chatResponse() == null || response.chatResponse().getResult() == null)
            return null;

        return response.chatResponse().getResult().getOutput().getText();
    }

}
