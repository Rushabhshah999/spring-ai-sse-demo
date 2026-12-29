package com.example.spring_ai_sse_demo;


import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.Map;

@Service
public class AiService {

    private final ChatClient chatClient;

    public AiService(ChatClient.Builder builder) {
        this.chatClient = builder.build();
    }

    // Keep existing method for normal calls without a model parameter
    public Map chat(String prompt) {
        return chat(prompt, null);
    }
    // Standard blocking call (waits for the full response)
    public Map chat(String prompt, String model) {

        var requestSpec = chatClient.prompt().user(prompt);
        if (model != null && !model.isBlank()) {
            // Pass the Builder directly (DO NOT call .build())
            requestSpec.options(OpenAiChatOptions.builder().model(model));
        }

        ChatResponse response = requestSpec.call().chatResponse();
        String text = response.getResult().getOutput().getText();
        var usage = response.getMetadata().getUsage();

        return Map.of(
                "output", text,
                "promptTokens", usage.getPromptTokens(),
                "completionTokens", usage.getCompletionTokens(),
                "totalTokens", usage.getTotalTokens()
        );

    }

    // Streaming call (returns chunks as OpenAI generates them)
    public Flux<String> streamChat(String prompt) {
        return chatClient.prompt()
                .user(prompt)
                .stream()
                .content();
    }
}
