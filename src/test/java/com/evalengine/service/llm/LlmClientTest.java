package com.evalengine.service.llm;

import com.evalengine.service.sandbox.JavaSandboxRunner;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.URI;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class LlmClientTest {

    @Test
    void bothMockVariantsCompileAndProduceTheSameResult() {
        var client = new MockLlmClient();
        var runner = new JavaSandboxRunner();
        var sourceA = client.generateCode("Sum 1 through 1000", "Sample", "a", 0.2);
        var sourceB = client.generateCode("Sum 1 through 1000", "Sample", "b", 0.8);

        assertNotEquals(sourceA, sourceB);
        var resultA = runner.run(sourceA, "Sample");
        var resultB = runner.run(sourceB, "Sample");
        assertTrue(resultA.passed(), resultA.errorMessage());
        assertTrue(resultB.passed(), resultB.errorMessage());
        assertEquals("500500", resultA.stdout().strip());
        assertEquals(resultA.stdout(), resultB.stdout());
    }

    @Test
    void sendsChatCompletionRequestAndReadsGeneratedCode() {
        var endpoint = URI.create("https://example.invalid/v1/chat/completions");
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new OpenAiCompatibleLlmClient(builder, endpoint, "test-key");
        server.expect(requestTo(endpoint))
                .andExpect(method(POST))
                .andExpect(header("Authorization", "Bearer test-key"))
                .andExpect(jsonPath("$.model").value("test-model"))
                .andExpect(jsonPath("$.temperature").value(0.8))
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.messages[1].content").value("Solve this"))
                .andRespond(withSuccess("""
                        {"id":"test","choices":[{"index":0,"message":{"role":"assistant","content":"class Sample {}"}}]}
                        """, APPLICATION_JSON));

        assertEquals("class Sample {}", client.generateCode("Solve this", "Sample", "test-model", 0.8));
        server.verify();
    }
}
