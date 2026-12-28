package com.example.spring_ai_sse_demo;


import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/api/ai")
public class AiController {

    private final AiService aiService;

    public AiController(AiService aiService) {
        this.aiService = aiService;
    }

    // Standard endpoint
    @GetMapping("/chat")
    public String chat(@RequestParam(defaultValue = "Give me a 1-sentence fun fact.") String prompt) {
        return aiService.chat(prompt);
    }

    // SSE Streaming endpoint
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> stream(@RequestParam(defaultValue = "Write a short haiku about Java.") String prompt) {
        return aiService.streamChat(prompt);
    }
}
