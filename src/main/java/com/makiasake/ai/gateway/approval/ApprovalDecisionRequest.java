package com.makiasake.ai.gateway.approval;

public record ApprovalDecisionRequest(Decision decision, String comment) {

    public enum Decision {
        APPROVE,
        REJECT
    }

}
