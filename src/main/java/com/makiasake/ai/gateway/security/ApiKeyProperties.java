package com.makiasake.ai.gateway.security;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "gateway.security")
record ApiKeyProperties(List<ApiKeyEntry> apiKeys) {

    ApiKeyProperties {
        apiKeys = apiKeys == null ? List.of() : List.copyOf(apiKeys);
    }

    record ApiKeyEntry(String key, String principalId, List<String> roles) {
        ApiKeyEntry {
            roles = roles == null ? List.of() : List.copyOf(roles);
        }
    }

}
