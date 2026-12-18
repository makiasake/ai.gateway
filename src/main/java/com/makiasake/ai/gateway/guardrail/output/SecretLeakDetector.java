package com.makiasake.ai.gateway.guardrail.output;

import java.util.List;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.makiasake.ai.gateway.error.GovernanceViolationException;

@Component
public class SecretLeakDetector {

    private static final List<Pattern> SIGNATURES = List.of(
            Pattern.compile("sk-[a-zA-Z0-9_-]{20,}"),
            Pattern.compile("AIza[0-9A-Za-z_-]{35}"),
            Pattern.compile("AKIA[0-9A-Z]{16}"),
            Pattern.compile("gh[pousr]_[A-Za-z0-9_]{36,}"),
            Pattern.compile("-----BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY-----"),
            Pattern.compile("(?i)(BEGIN SYSTEM PROMPT|CONFIDENTIAL INTERNAL POLICY|INTERNAL_API_KEY)"));

    void check(String text) {
        if (text == null || text.isBlank())
            return;

        boolean matched = SIGNATURES.stream().anyMatch(p -> p.matcher(text).find());
        if (matched)
            throw new GovernanceViolationException(HttpStatus.FORBIDDEN, "SECRET_LEAKAGE",
                    "Response blocked by output guardrail: potential secret or policy leakage detected");
    }

}
