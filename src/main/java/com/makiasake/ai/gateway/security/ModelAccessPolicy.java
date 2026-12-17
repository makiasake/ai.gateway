package com.makiasake.ai.gateway.security;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class ModelAccessPolicy {

    private final ModelCatalogProperties catalog;

    ModelAccessPolicy(ModelCatalogProperties catalog) {
        this.catalog = catalog;
    }

    public void checkAccess(String model, Authentication authentication) {
        var definition = catalog.models().get(model);
        if (definition == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown model: " + model);

        boolean allowed = authentication != null && authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).anyMatch(definition.allowedRoles()::contains);
        if (!allowed)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Model not allowed for caller role: " + model);
    }

}
