package com.makiasake.ai.gateway.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Optional;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    static final String HEADER_NAME = "X-API-Key";
    private final ApiKeyProperties properties;

    ApiKeyAuthenticationFilter(ApiKeyProperties properties) {
        this.properties = properties;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String apiKey = request.getHeader(HEADER_NAME);

        if (apiKey != null && !apiKey.isBlank()) {
            findEntry(apiKey).ifPresent(entry -> {
                var authorities = entry.roles().stream().map(SimpleGrantedAuthority::new).toList();
                var auth = UsernamePasswordAuthenticationToken.authenticated(entry.principalId(), null, authorities);
                SecurityContextHolder.getContext().setAuthentication(auth);
            });
        }

        filterChain.doFilter(request, response);
    }

    private Optional<ApiKeyProperties.ApiKeyEntry> findEntry(String candidate) {
        byte[] candidateBytes = candidate.getBytes(StandardCharsets.UTF_8);
        return properties.apiKeys().stream()
                .filter(entry -> entry.key() != null
                        && MessageDigest.isEqual(candidateBytes, entry.key().getBytes(StandardCharsets.UTF_8)))
                .findFirst();
    }

}
