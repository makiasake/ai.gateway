package com.makiasake.ai.gateway.security;

import java.util.Map;
import java.util.Set;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "gateway")
record ModelCatalogProperties(Map<String, ModelDefinition> models) {

    ModelCatalogProperties {
        models = models == null ? Map.of() : Map.copyOf(models);
    }

    record ModelDefinition(String provider, Set<String> allowedRoles) {
        ModelDefinition {
            allowedRoles = allowedRoles == null ? Set.of() : Set.copyOf(allowedRoles);
        }
    }
}
