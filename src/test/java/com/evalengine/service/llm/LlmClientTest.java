package com.evalengine.service.llm;

import com.evalengine.model.ExecutionMode;
import com.evalengine.service.sandbox.JavaSandboxRunner;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.URI;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class LlmClientTest {

    @Test
    void allCuratedDemoProblemsCompileAndPassTheirTestCases() {
        var client = new MockLlmClient();
        var runner = new JavaSandboxRunner();
        assertEquals(10, DemoProblemCatalog.all().size());

        for (var problem : DemoProblemCatalog.all()) {
            var genA = client.generateCode(problem.prompt(), problem.className(), "demo-fast", 0.2, problem.id(), "A");
            var genB = client.generateCode(problem.prompt(), problem.className(), "demo-readable", 0.8, problem.id(), "B");
            assertTrue(genA.demoMode());
            assertTrue(genB.demoMode());
            assertNotEquals(genA.rawText(), genB.rawText());

            var resA = runner.execute(genA.rawText(), problem.className(), problem.defaultTestCases());
            var resB = runner.execute(genB.rawText(), problem.className(), problem.defaultTestCases());
            assertTrue(resA.passed(), problem.id() + " variant A failed: " + resA.errorMessage());
            assertTrue(resB.passed(), problem.id() + " variant B failed: " + resB.errorMessage());
        }
    }

    @Test
    void mockClientRejectsUnsupportedPromptWithHelpfulMessage() {
        var client = new MockLlmClient();
        var ex = assertThrows(IllegalArgumentException.class,
                () -> client.generateCode("Build a Raft consensus engine", "RaftNode", "demo-fast", 0.2, null, "A"));
        assertTrue(ex.getMessage().contains("EVAL_LLM_MODE=live"));
    }

    @Test
    void sendsChatCompletionRequestCapturesUsageAndRetriesOn429() {
        var endpoint = URI.create("https://example.invalid/v1/chat/completions");
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new OpenAiCompatibleLlmClient(builder, endpoint, "test-key", ExecutionMode.LIVE, false, 2, 0L);

        server.expect(requestTo(endpoint))
                .andExpect(method(POST))
                .andExpect(header("Authorization", "Bearer test-key"))
                .andExpect(jsonPath("$.model").value("test-model"))
                .andExpect(jsonPath("$.temperature").value(0.8))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(requestTo(endpoint))
                .andExpect(method(POST))
                .andRespond(withSuccess("""
                        {
                          "id": "test",
                          "choices": [{"index": 0, "message": {"role": "assistant", "content": "class Sample {}"}}],
                          "usage": {"prompt_tokens": 25, "completion_tokens": 12, "total_tokens": 37}
                        }
                        """, APPLICATION_JSON));

        var result = client.generateCode("Solve this", "Sample", "test-model", 0.8, null, "B");
        assertEquals("class Sample {}", result.rawText());
        assertEquals(25, result.promptTokens());
        assertEquals(12, result.completionTokens());
        assertEquals(37, result.totalTokens());
        assertEquals(ExecutionMode.LIVE, client.executionMode());
        server.verify();
    }

    @Test
    void rejectsInsecureHttpUrlInLiveMode() {
        assertThrows(IllegalArgumentException.class, () ->
                new OpenAiCompatibleLlmClient(RestClient.builder(), URI.create("http://example.invalid/v1/chat/completions"),
                        "key", ExecutionMode.LIVE, false, 1, 0L));
    }

    @Test
    void allowsHttpOllamaWithoutApiKey() {
        var endpoint = URI.create("http://localhost:11434/v1/chat/completions");
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new OpenAiCompatibleLlmClient(builder, endpoint, "", ExecutionMode.OLLAMA, true, 0, 0L);
        server.expect(requestTo(endpoint))
                .andRespond(withSuccess("""
                        {"choices":[{"message":{"content":"public class Demo {}"}}]}
                        """, APPLICATION_JSON));
        var result = client.generateCode("Test", "Demo", "qwen2.5-coder", 0.2, null, "A");
        assertEquals("public class Demo {}", result.rawText());
        assertEquals(ExecutionMode.OLLAMA, client.executionMode());
        server.verify();
    }
}
