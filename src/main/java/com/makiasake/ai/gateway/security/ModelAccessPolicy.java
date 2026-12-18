package com.makiasake.ai.gateway.security;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;

import com.makiasake.ai.gateway.error.GovernanceViolationException;

@Component
public class ModelAccessPolicy {

    private final ModelCatalogProperties catalog;

    ModelAccessPolicy(ModelCatalogProperties catalog) {
        this.catalog = catalog;
    }

    public void checkAccess(String model, Authentication authentication) {
        var definition = catalog.models().get(model);
        if (definition == null)
            throw new GovernanceViolationException(HttpStatus.BAD_REQUEST, "UNKNOWN_MODEL", "Unknown model: " + model);

        boolean allowed = authentication != null && authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).anyMatch(definition.allowedRoles()::contains);
        if (!allowed)
            throw new GovernanceViolationException(HttpStatus.FORBIDDEN, "MODEL_NOT_ALLOWED",
                    "Model not allowed for caller role: " + model);
    }

    public String resolveProvider(String model) {
        var definition = catalog.models().get(model);
        return definition != null && definition.provider() != null ? definition.provider() : "unknown";
    }

}
