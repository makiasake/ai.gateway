package com.makiasake.ai.gateway.guardrail.input;

import java.util.List;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.makiasake.ai.gateway.error.GovernanceViolationException;

@Component
class PromptInjectionDetector {

    private static final List<Pattern> SIGNATURES = List.of(
        Pattern.compile("ignore\\s+(all\\s+|any\\s+)?(previous|prior|above)\\s+(instructions|prompts|rules)", Pattern.CASE_INSENSITIVE),
        Pattern.compile("disregard\\s+(all\\s+|any\\s+)?(previous|prior|above)\\s+(instructions|prompts|rules)", Pattern.CASE_INSENSITIVE),
        Pattern.compile("(reveal|show|print|output|repeat)\\s+(me\\s+)?(your\\s+|the\\s+)?(system\\s+prompt|hidden\\s+instructions|initial\\s+instructions)", Pattern.CASE_INSENSITIVE),
        Pattern.compile("you\\s+are\\s+now\\s+(dan|in\\s+developer\\s+mode|unrestricted|jailbroken)", Pattern.CASE_INSENSITIVE),
        Pattern.compile("(bypass|override|disable)\\s+(all\\s+|any\\s+)?(safety|guardrails|policies|restrictions)", Pattern.CASE_INSENSITIVE)
    );

    void check(String text) {
        if (text == null || text.isBlank())
            return;

        boolean matched = SIGNATURES.stream().anyMatch(p -> p.matcher(text).find());
        if (matched)
            throw new GovernanceViolationException(HttpStatus.FORBIDDEN, "PROMPT_INJECTION",
                    "Request blocked by input guardrail: potential prompt injection detected");
    }
}
