package com.makiasake.ai.gateway.chat;

import org.springframework.stereotype.Service;

import com.makiasake.ai.gateway.chat.dto.ChatCompletionRequest;
import com.makiasake.ai.gateway.chat.dto.ChatCompletionResponse;
import com.makiasake.ai.gateway.chat.dto.Usage;

@Service
class ChatCompletionService {

    ChatCompletionResponse complete(ChatCompletionRequest request) {
        String lastMessage = request.messages().getLast().content();
        return ChatCompletionResponse.of(request.model(), "echo: " + lastMessage, "stop", new Usage(0,0,0));
    }

}
