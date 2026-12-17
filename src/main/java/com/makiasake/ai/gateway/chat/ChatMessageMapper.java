package com.makiasake.ai.gateway.chat;

import java.util.List;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.makiasake.ai.gateway.chat.dto.ChatMessage;
import com.makiasake.ai.gateway.error.GovernanceViolationException;

@Component
class ChatMessageMapper {

    List<Message> toMessages(List<ChatMessage> messages) {
        return messages.stream().map(this::toMessage).toList();
    }

    private Message toMessage(ChatMessage m) {
        return switch (m.role()) {
            case "system" -> new SystemMessage(m.content());
            case "user" -> new UserMessage(m.content());
            case "assistant" -> new AssistantMessage(m.content());
            default -> throw new GovernanceViolationException(HttpStatus.BAD_REQUEST, "UNSUPPORTED_ROLE",
                    "Unsupported role: " + m.role());
        };
    }

}
