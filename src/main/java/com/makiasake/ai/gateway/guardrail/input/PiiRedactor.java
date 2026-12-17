package com.makiasake.ai.gateway.guardrail.input;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

@Component
class PiiRedactor {

    private record Rule(String guardrailName, Pattern pattern, String placeholder) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule("PII_EMAIL",
                    Pattern.compile("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}"),
                    "[REDACTED_EMAIL]"),
            new Rule("PII_CPF",
                    Pattern.compile("\\b\\d{3}\\.\\d{3}\\.\\d{3}-\\d{2}\\b"),
                    "[REDACTED_CPF]"),
            new Rule("PII_SSN",
                    Pattern.compile("\\b\\d{3}-\\d{2}-\\d{4}\\b"),
                    "[REDACTED_SSN]"),
            new Rule("PII_CREDIT_CARD",
                    Pattern.compile("(?<!\\d)(?:\\d[ -]?){13,16}(?!\\d)"),
                    "[REDACTED_CREDIT_CARD]"),
            new Rule("PII_PHONE",
                    Pattern.compile(
                            "(?<!\\d)(?:\\+?\\d{1,3}[\\s.-]?)?(?:\\(?\\d{2,3}\\)?[\\s.-]?)\\d{4,5}[\\s.-]?\\d{4}(?!\\d)"),
                    "[REDACTED_PHONE]"));

    RedactionResult redact(String text) {
        if (text == null || text.isEmpty())
            return new RedactionResult(text, Set.of());

        String sanitized = text;
        Set<String> triggered = new LinkedHashSet<>();

        for (Rule rule : RULES) {
            var matcher = rule.pattern().matcher(sanitized);
            if (matcher.find()) {
                sanitized = matcher.replaceAll(rule.placeholder());
                triggered.add(rule.guardrailName());
            }
        }

        return new RedactionResult(sanitized, Set.copyOf(triggered));
    }

    record RedactionResult(String text, Set<String> triggeredGuardrails) {
    }
}
