package com.makiasake.ai.gateway.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "gateway.rate-limit")
record RateLimitProperties(int requestsPerMinute, long dailyTokenLimit) {

    RateLimitProperties {
        requestsPerMinute = (requestsPerMinute <= 0) ? 20 : requestsPerMinute;
        dailyTokenLimit = (dailyTokenLimit <= 0) ? 100_000L : dailyTokenLimit;
    }
}
