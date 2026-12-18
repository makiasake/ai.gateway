package com.makiasake.ai.gateway.approval;

import java.util.List;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/governance/approvals")
class ApprovalController {

    private final ApprovalService approvalService;

    ApprovalController(ApprovalService approvalService) {
        this.approvalService = approvalService;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    List<ApprovalDecisionResponse> listPending() {
        return approvalService.listPending();
    }

    @PostMapping(path = "/{approvalId}/decision", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    ApprovalDecisionResponse decide(
            @PathVariable UUID approvalId,
            @RequestBody ApprovalDecisionRequest request,
            Authentication authentication) {
        return approvalService.decide(approvalId, request, authentication);
    }

}
