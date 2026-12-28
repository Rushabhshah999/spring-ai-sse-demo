    package com.example.spring_ai_chat_boat_demo;
    
    import org.springframework.ai.chat.client.ChatClient;
    import org.springframework.ai.chat.client.advisor.api.Advisor;
    import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
    import org.springframework.ai.chat.messages.Message;
    import org.springframework.ai.chat.messages.MessageType;
    import org.springframework.ai.chat.model.ChatResponse;
    import org.springframework.ai.chat.prompt.PromptTemplate;
    import org.springframework.ai.document.Document;
    import org.springframework.ai.reader.tika.TikaDocumentReader;
    import org.springframework.ai.session.EventFilter;
    import org.springframework.ai.session.SessionService;
    import org.springframework.ai.session.advisor.SessionAdvisors;
    import org.springframework.ai.session.compaction.TurnCountTrigger;
    import org.springframework.ai.session.compaction.WindowCompactionStrategy;
    import org.springframework.ai.transformer.splitter.TokenTextSplitter;
    import org.springframework.ai.vectorstore.SearchRequest;
    import org.springframework.ai.vectorstore.VectorStore;
    import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
    import org.springframework.core.io.Resource;
    import org.springframework.jdbc.core.JdbcTemplate;
    import org.springframework.stereotype.Service;
    import reactor.core.publisher.Flux;
    import org.springframework.ai.session.EventFilter;
    import java.util.List;
    
    @Service
    public class AiChatBoatService {
    
        private final SessionService sessionService;
        private final ChatClient chatClient;
        private final VectorStore vectorStore;
        private final JdbcTemplate jdbcTemplate;
        private final AllowanceTools allowanceTools;
    
        public AiChatBoatService(AllowanceTools allowanceTools , ChatClient.Builder builder,
                                 SessionService sessionService,
                                 VectorStore vectorStore,
                                 JdbcTemplate jdbcTemplate) {
            this.allowanceTools = allowanceTools;
            this.sessionService = sessionService;
            this.vectorStore = vectorStore;
            this.jdbcTemplate = jdbcTemplate;
    
            var sessionAdvisors = SessionAdvisors.builder(sessionService)
                    .compaction(new TurnCountTrigger(3), WindowCompactionStrategy.builder()
                            .lastTurns(2)
                            .build())
                    .memory(memory -> memory.eventFilter(EventFilter.lastN(4)))
                    .build();
    
            var qaPromptTemplate = new PromptTemplate("""
            {query}
    
            Context information from uploaded documents is below (may be empty if no relevant documents match):
            ---------------------
            {question_answer_context}
            ---------------------
    
            Instructions:
            - If relevant context is provided above, use it to answer accurately.
            - If the context above is empty and the user is chatting normally or asking about earlier messages in this conversation, answer using our conversation history and your general knowledge.
            - Only say you couldn't find the information if the user specifically asks about an uploaded file and the context above is empty.
            """);
    
            var qaAdvisor = QuestionAnswerAdvisor.builder(vectorStore)
                    .searchRequest(SearchRequest.builder()
                            .similarityThreshold(0.30)
                            .topK(4)
                            .build())
                    .promptTemplate(qaPromptTemplate)
                    .build();
    
    
            this.chatClient = builder
                    .defaultSystem("You are a helpful AI assistant. Use uploaded document context and database tools when relevant.")
                    .defaultAdvisors(sessionAdvisors.toArray(new Advisor[0]))
                    .defaultAdvisors(qaAdvisor)
                    .defaultTools(allowanceTools)
                    .build();
        }
    
        public record ChatMessageDto(String role, String content) {}
    
        public List<ChatMessageDto> getHistory(String sessionId) {
            List<Message> messages = sessionService.getMessages(sessionId);
            if (messages == null) return List.of();
    
            return messages.stream()
                    .filter(m -> m.getMessageType() == MessageType.USER || m.getMessageType() == MessageType.ASSISTANT)
                    .map(m -> new ChatMessageDto(
                            m.getMessageType() == MessageType.USER ? "user" : "bot",
                            m.getText()
                    ))
                    .toList();
        }
    
        public void deleteFile(String sessionId, String filename) {
            var b = new FilterExpressionBuilder();
            var filter = b.and(b.eq("session_id", sessionId), b.eq("file_name", filename)).build();
            vectorStore.delete(filter);
        }
    
        public int ingestFile(Resource resource, String filename, String sessionId) {
            deleteFile(sessionId, filename);
    
            List<Document> docs = new TikaDocumentReader(resource).get();
            List<Document> chunks = TokenTextSplitter.builder()
                    .withChunkSize(800)
                    .withChunkOverlap(150)
                    .build()
                    .apply(docs);
    
            chunks.forEach(doc -> {
                doc.getMetadata().put("file_name", filename);
                doc.getMetadata().put("session_id", sessionId);
            });
            vectorStore.add(chunks);
            return chunks.size();
        }
    
        public String ask(String sessionId, String msg) {
            return chatClient.prompt()
                    .user(msg)
                    .advisors(SessionAdvisors.session(sessionId))
                    .advisors(a -> a.param(QuestionAnswerAdvisor.FILTER_EXPRESSION, "session_id == '" + sessionId + "'"))
                    .call()
                    .content();
        }
    
        public Flux<ChatResponse> streamResponse(String sessionId, String msg) {
            return chatClient.prompt()
                    .user(msg)
                    .advisors(SessionAdvisors.session(sessionId))
                    .advisors(a -> a.param(QuestionAnswerAdvisor.FILTER_EXPRESSION, "session_id == '" + sessionId + "'"))
                    .stream()
                    .chatResponse();
        }
    
        public List<String> listFiles(String sessionId) {
            String sql = "SELECT DISTINCT metadata->>'file_name' FROM vector_store WHERE metadata->>'session_id' = ?";
            return jdbcTemplate.queryForList(sql, String.class, sessionId);
        }
    
        public void clearStore(String sessionId) {
            var filter = new FilterExpressionBuilder().eq("session_id", sessionId).build();
            vectorStore.delete(filter);
        }
    
        public void deleteSession(String sessionId) {
            clearStore(sessionId);
            sessionService.delete(sessionId);
        }
    }
