package com.makiasake.ai.gateway.guardrail.input;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;

@Component
public class InputGuardrailAdvisor implements CallAdvisor {

    public static final String GUARDRAILS_TRIGGERED_KEY = "guardrailsTriggered";

    private final PromptInjectionDetector injectionDetector;
    private final PiiRedactor piiRedactor;

    InputGuardrailAdvisor(PromptInjectionDetector injectionDetector, PiiRedactor piiRedactor) {
        this.injectionDetector = injectionDetector;
        this.piiRedactor = piiRedactor;
    }

    @Override
    public String getName() {
        return getClass().getSimpleName();
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        Prompt originalPrompt = request.prompt();
        List<Message> sanitizedMessages = new ArrayList<>();
        Set<String> triggered = new LinkedHashSet<>();

        for (Message message : originalPrompt.getInstructions()) {
            if (message instanceof UserMessage userMessage) {
                String text = userMessage.getText();
                injectionDetector.check(text);

                var redaction = piiRedactor.redact(text);
                triggered.addAll(redaction.triggeredGuardrails());
                sanitizedMessages.add(new UserMessage(redaction.text()));
            } else {
                sanitizedMessages.add(message);
            }
        }

        Prompt sanitizedPrompt = new Prompt(sanitizedMessages, originalPrompt.getOptions());
        var updatedContext = new HashMap<>(request.context());

        if (updatedContext.get(GUARDRAILS_TRIGGERED_KEY) instanceof Set<?> existing) {
            @SuppressWarnings("unchecked")
            Set<String> shared = (Set<String>) existing;
            shared.addAll(triggered);
        } else {
            updatedContext.put(GUARDRAILS_TRIGGERED_KEY, Set.copyOf(triggered));
        }

        ChatClientRequest mutatedRequest = request.mutate()
                .prompt(sanitizedPrompt)
                .context(updatedContext)
                .build();

        return chain.nextCall(mutatedRequest);
    }

}
