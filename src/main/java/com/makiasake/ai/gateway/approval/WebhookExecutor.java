package com.makiasake.ai.gateway.approval;

import org.springframework.stereotype.Component;

@Component
public class WebhookExecutor {

    public String execute(String targetUrl, String eventType, String payload) {
        return "Webhook dispatched to " + targetUrl + " (eventType=" + eventType + ")";
    }

}
