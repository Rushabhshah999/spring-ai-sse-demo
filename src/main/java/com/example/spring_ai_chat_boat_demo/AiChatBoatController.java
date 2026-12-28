package com.example.spring_ai_chat_boat_demo;

import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.document.Document;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/ai")
public class    AiChatBoatController {
    private final AiChatBoatService svc;

    public AiChatBoatController(AiChatBoatService svc) {
        this.svc = svc;
    }

    @GetMapping("/history")
    public Mono<List<AiChatBoatService.ChatMessageDto>> history(@RequestParam String sessionId) {
        return Mono.fromCallable(() -> svc.getHistory(sessionId))
                .subscribeOn(Schedulers.boundedElastic());
    }

    @GetMapping("/chatboat")
    public Mono<String> chat(@RequestParam(defaultValue = "demo") String sessionId, @RequestParam String prompt) {
        return Mono.fromCallable(() -> svc.ask(sessionId, prompt))
                .subscribeOn(Schedulers.boundedElastic());
    }

    @GetMapping(value = "/streamboat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> stream(@RequestParam(defaultValue = "demo") String sessionId,
                                                @RequestParam String prompt) {
        Set<String> sources = new LinkedHashSet<>();

        return svc.streamResponse(sessionId, prompt)
                .subscribeOn(Schedulers.boundedElastic())
                .flatMap(response -> {
                    List<Document> docs = response.getMetadata().get(QuestionAnswerAdvisor.RETRIEVED_DOCUMENTS);
                    if (docs != null) {
                        docs.forEach(d -> {
                            Object name = d.getMetadata().get("file_name");
                            if (name != null) sources.add(name.toString());
                        });
                    }

                    String text = (response.getResult() != null && response.getResult().getOutput() != null)
                            ? response.getResult().getOutput().getText()
                            : null;

                    return (text != null && !text.isEmpty())
                            ? Flux.just(ServerSentEvent.builder(text).build())
                            : Flux.empty();
                })
                .concatWith(Flux.defer(() -> sources.isEmpty()
                        ? Flux.empty()
                        : Flux.just(ServerSentEvent.<String>builder(String.join(", ", sources))
                        .event("sources")
                        .build())))
                .concatWith(Flux.just(ServerSentEvent.<String>builder("DONE")
                        .event("done")
                        .build()));
    }

    @DeleteMapping("/session")
    public Mono<String> deleteSession(@RequestParam String sessionId) {
        return Mono.fromRunnable(() -> svc.deleteSession(sessionId))
                .subscribeOn(Schedulers.boundedElastic())
                .thenReturn("Deleted session and documents.");
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Mono<String> upload(@RequestParam(defaultValue = "demo") String sessionId,
                               @RequestPart("file") Mono<FilePart> filePartMono) {
        return filePartMono.flatMap(part -> {
            try {
                String cleanFilename = Path.of(part.filename()).getFileName().toString();
                Path tempFile = Files.createTempFile("rag-", "-" + cleanFilename);
                return part.transferTo(tempFile)
                        .then(Mono.fromCallable(() -> {
                            try {
                                int chunks = svc.ingestFile(new FileSystemResource(tempFile), cleanFilename, sessionId);
                                return "Indexed '" + cleanFilename + "' (" + chunks + " chunks)";
                            } finally {
                                Files.deleteIfExists(tempFile);
                            }
                        }).subscribeOn(Schedulers.boundedElastic()));
            } catch (IOException e) {
                return Mono.error(e);
            }
        });
    }

    @GetMapping("/documents")
    public Mono<List<String>> documents(@RequestParam(defaultValue = "demo") String sessionId) {
        return Mono.fromCallable(() -> svc.listFiles(sessionId))
                .subscribeOn(Schedulers.boundedElastic());
    }

    @DeleteMapping("/documents")
    public Mono<String> deleteDocument(@RequestParam(defaultValue = "demo") String sessionId,
                                       @RequestParam String fileName) {
        return Mono.fromRunnable(() -> svc.deleteFile(sessionId, fileName))
                .subscribeOn(Schedulers.boundedElastic())
                .thenReturn("Deleted '" + fileName + "'");
    }

    @DeleteMapping("/clear")
    public Mono<String> clear(@RequestParam(defaultValue = "demo") String sessionId) {
        return Mono.fromRunnable(() -> svc.clearStore(sessionId))
                .subscribeOn(Schedulers.boundedElastic())
                .thenReturn("Cleared all documents for this session.");
    }
}
