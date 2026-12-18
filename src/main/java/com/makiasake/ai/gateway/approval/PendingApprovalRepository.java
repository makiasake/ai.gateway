package com.makiasake.ai.gateway.approval;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PendingApprovalRepository extends JpaRepository<PendingApproval, UUID> {
    List<PendingApproval> findByStatusOrderByCreatedAtAsc(ApprovalStatus status);
}
