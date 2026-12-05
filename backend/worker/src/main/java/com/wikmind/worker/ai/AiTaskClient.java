package com.wikmind.worker.ai;

import com.wikmind.worker.config.AiProperties;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;

@Component
public class AiTaskClient {

    private final AiProperties properties;
    private final ChatModel chatModel;
    private final Map<String, ChatClient> clients = new ConcurrentHashMap<>();
    private final Semaphore concurrency;

    public AiTaskClient(AiProperties properties, ChatModel chatModel) {
        this.properties = properties;
        this.chatModel = chatModel;
        this.concurrency = new Semaphore(Math.max(1, properties.maxConcurrency()));
    }

    public <T> T call(String task, String systemPrompt, String userPrompt, Class<T> resultType) {
        concurrency.acquireUninterruptibly();
        try {
            return client(task).prompt().system(systemPrompt).user(userPrompt).call().entity(resultType);
        } finally {
            concurrency.release();
        }
    }

    public String model(String task) {
        AiProperties.TaskConfiguration configuration = properties.tasks().get(task);
        if (configuration == null || configuration.model() == null || configuration.model().isBlank()) {
            throw new IllegalStateException("No AI model configured for task " + task);
        }
        return configuration.model();
    }

    ChatClient client(String task) {
        return clients.computeIfAbsent(task, key -> ChatClient.builder(chatModel)
                .defaultOptions(ChatOptions.builder().model(model(key)))
                .build());
    }
}
