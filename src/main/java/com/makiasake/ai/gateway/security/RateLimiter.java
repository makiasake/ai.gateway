package com.makiasake.ai.gateway.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.makiasake.ai.gateway.error.GovernanceViolationException;

@Component
public class RateLimiter {

    private static final Duration WINDOW = Duration.ofMinutes(1);

    private final RateLimitProperties properties;
    private final Clock clock;
    private final ConcurrentHashMap<String, PrincipalUsage> usageByPrincipal = new ConcurrentHashMap<>();

    RateLimiter(RateLimitProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public void checkAndConsumeRequest(String principalId) {
        PrincipalUsage usage = usageByPrincipal.computeIfAbsent(principalId, k -> new PrincipalUsage());
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);

        synchronized (usage) {
            usage.resetDayIfNeeded(today);
            if (usage.tokensUsedToday >= properties.dailyTokenLimit())
                throw new GovernanceViolationException(HttpStatus.TOO_MANY_REQUESTS, "DAILY_TOKEN_QUOTA_EXCEEDED",
                        "Daily token quota exceeded");

            Instant cutoff = now.minus(WINDOW);
            while (!usage.requestTimestamps.isEmpty() && usage.requestTimestamps.peekFirst().isBefore(cutoff))
                usage.requestTimestamps.pollFirst();

            if (usage.requestTimestamps.size() >= properties.requestsPerMinute())
                throw new GovernanceViolationException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMIT_EXCEEDED",
                        "Rate limit exceeded");

            usage.requestTimestamps.addLast(now);
        }
    }

    public void recordTokens(String principalId, int tokens) {
        if (tokens <= 0)
            return;

        PrincipalUsage usage = usageByPrincipal.computeIfAbsent(principalId, k -> new PrincipalUsage());
        LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);

        synchronized (usage) {
            usage.resetDayIfNeeded(today);
            usage.tokensUsedToday += tokens;
        }
    }

    private static class PrincipalUsage {
        final Deque<Instant> requestTimestamps = new ArrayDeque<>();
        LocalDate day;
        long tokensUsedToday;

        void resetDayIfNeeded(LocalDate today) {
            if (!today.equals(day)) {
                day = today;
                tokensUsedToday = 0;
            }
        }
    }

}
