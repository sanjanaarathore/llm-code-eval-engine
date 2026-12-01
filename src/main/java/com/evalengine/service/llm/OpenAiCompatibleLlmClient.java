package com.evalengine.service.llm;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.util.List;

/** Generates Java source through an OpenAI-compatible Chat Completions endpoint. */
@Service
@ConditionalOnProperty(prefix = "eval.llm", name = "mode", havingValue = "live")
public class OpenAiCompatibleLlmClient implements LlmClient {

    private final RestClient client;
    private final URI endpoint;

    /** Creates an authenticated client for the configured completions endpoint. */
    public OpenAiCompatibleLlmClient(RestClient.Builder builder,
                                     @Value("${eval.llm.api-url}") URI endpoint,
                                     @Value("${eval.llm.api-key}") String apiKey) {
        if (apiKey.isBlank() || !endpoint.isAbsolute()) {
            throw new IllegalArgumentException("Live LLM mode requires an absolute API URL and an API key.");
        }
        this.endpoint = endpoint;
        this.client = builder.defaultHeaders(headers -> headers.setBearerAuth(apiKey))
                .build();
    }

    /** Submits the coding prompt and returns the first completion's text. */
    @Override
    public String generateCode(String prompt, String className, String modelName, double temperature) {
        var instructions = """
                Return only Java 21 source for a standalone program. Use no package declaration.
                Declare public class %s with a public static void main(String[] args) entry point.
                Use only the Java standard library.
                """.formatted(className);
        var request = new ChatRequest(modelName, temperature,
                List.of(new Message("system", instructions), new Message("user", prompt)));
        var response = client.post()
                .uri(endpoint)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(ChatResponse.class);
        if (response == null || response.choices() == null || response.choices().isEmpty()) {
            throw new IllegalStateException("The LLM response did not contain a completion choice.");
        }
        var message = response.choices().getFirst().message();
        if (message == null || message.content() == null || message.content().isBlank()) {
            throw new IllegalStateException("The LLM response did not contain generated source code.");
        }
        return message.content();
    }

    private record ChatRequest(String model, double temperature, List<Message> messages) {
    }

    private record ChatResponse(List<Choice> choices) {
    }

    private record Choice(Message message) {
    }

    private record Message(String role, String content) {
    }
}
