package com.makiasake.ai.gateway.audit;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface GovernanceAuditLogRepository extends JpaRepository<GovernanceAuditLog, Long> {
    Optional<GovernanceAuditLog> findByTraceId(UUID traceId);
}
