package com.evalengine;

import com.evalengine.config.AppProperties;
import com.evalengine.config.DemoDataSeeder;
import com.evalengine.model.ExecutionMode;
import com.evalengine.repository.EvalTaskRepository;
import com.evalengine.repository.UserAccountRepository;
import com.evalengine.service.eval.DuplicateDetector;
import com.evalengine.service.eval.EvalOrchestrationService;
import com.evalengine.service.eval.PassAtKCalculator;
import com.evalengine.service.eval.ReviewService;
import com.evalengine.service.export.JsonlExportService;
import com.evalengine.service.llm.DemoProblemCatalog;
import com.evalengine.service.llm.LlmClient;
import com.evalengine.service.llm.OpenAiCompatibleLlmClient;
import com.evalengine.service.sandbox.CodeExtractor;
import com.evalengine.service.sandbox.OutputComparator;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.URI;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class CodeBenchRegressionTest {

    private static AppProperties demoSeedProps() {
        return new AppProperties(
                "1.0.0",
                new AppProperties.LlmProperties("ollama", "http://host.docker.internal:11434/v1/chat/completions",
                        "", false, "qwen2.5-coder:3b", "qwen2.5-coder:3b", "qwen2.5-coder:3b",
                        1, 0L, 180, 1, 1536, "strategy"),
                new AppProperties.SandboxProperties("worker", "http://sandbox-worker:8090", "tok", 5, 5, 65536, 2),
                new AppProperties.CorsProperties("http://localhost:8081"),
                new AppProperties.RateLimitProperties(false, 20, 30),
                new AppProperties.DemoProperties(true, "demo", "demo@local", "Pass1234!", "rev", "rev@local", "Pass1234!")
        );
    }

    @Test
    void demoDataSeederDoesNotSeedInOllamaModeEvenWhenFlagEnabled() {
        var users = mock(UserAccountRepository.class);
        var tasks = mock(EvalTaskRepository.class);
        var encoder = mock(PasswordEncoder.class);
        var orch = mock(EvalOrchestrationService.class);
        var reviews = mock(ReviewService.class);
        var llm = mock(LlmClient.class);
        when(llm.executionMode()).thenReturn(ExecutionMode.OLLAMA);

        var seeder = new DemoDataSeeder(demoSeedProps(), users, tasks, encoder, orch, reviews, llm);
        seeder.seedIfEnabled();

        verifyNoInteractions(users, tasks, encoder, orch, reviews);
    }

    @Test
    void demoDataSeederDoesNotSeedInLiveModeEvenWhenFlagEnabled() {
        var users = mock(UserAccountRepository.class);
        var tasks = mock(EvalTaskRepository.class);
        var encoder = mock(PasswordEncoder.class);
        var orch = mock(EvalOrchestrationService.class);
        var reviews = mock(ReviewService.class);
        var llm = mock(LlmClient.class);
        when(llm.executionMode()).thenReturn(ExecutionMode.LIVE);

        var seeder = new DemoDataSeeder(demoSeedProps(), users, tasks, encoder, orch, reviews, llm);
        seeder.seedIfEnabled();

        verifyNoInteractions(users, tasks, encoder, orch, reviews);
    }

    @Test
    void plainHttpAllowedOnlyForApprovedLocalOllamaHosts() {
        assertTrue(OpenAiCompatibleLlmClient.isApprovedLocalHttpHost("localhost"));
        assertTrue(OpenAiCompatibleLlmClient.isApprovedLocalHttpHost("127.0.0.1"));
        assertTrue(OpenAiCompatibleLlmClient.isApprovedLocalHttpHost("host.docker.internal"));
        assertTrue(OpenAiCompatibleLlmClient.isApprovedLocalHttpHost("ollama"));
        assertFalse(OpenAiCompatibleLlmClient.isApprovedLocalHttpHost("api.openai.com"));
        assertFalse(OpenAiCompatibleLlmClient.isApprovedLocalHttpHost("192.168.1.50"));

        assertThrows(IllegalArgumentException.class, () ->
                OpenAiCompatibleLlmClient.validateEndpoint(URI.create("http://evil.example/v1/chat/completions"), ExecutionMode.OLLAMA));
        assertThrows(IllegalArgumentException.class, () ->
                OpenAiCompatibleLlmClient.validateEndpoint(URI.create("http://127.0.0.1:11434/v1/chat/completions"), ExecutionMode.LIVE));
        assertNotNull(OpenAiCompatibleLlmClient.validateEndpoint(
                URI.create("http://host.docker.internal:11434/v1/chat/completions"), ExecutionMode.OLLAMA));
        assertNotNull(OpenAiCompatibleLlmClient.validateEndpoint(
                URI.create("https://api.openai.com/v1/chat/completions"), ExecutionMode.LIVE));
    }

    @Test
    void contractTestOllamaStrategyComparisonAndMetadata() {
        URI endpoint = URI.create("http://127.0.0.1:11434/v1/chat/completions");
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new OpenAiCompatibleLlmClient(builder, endpoint, "", ExecutionMode.OLLAMA, 0, 0L, 1536, "strategy");

        server.expect(requestTo(endpoint))
                .andExpect(jsonPath("$.stream").value(false))
                .andExpect(jsonPath("$.max_tokens").value(1536))
                .andExpect(jsonPath("$.model").value("qwen2.5-coder:3b"))
                .andRespond(withSuccess("""
                        {
                          "id": "chatcmpl-local-1",
                          "model": "qwen2.5-coder:3b",
                          "choices": [{"finish_reason": "stop", "message": {"role": "assistant", "content": "```java\\npublic class Solution { public static void main(String[] a){} }\\n```"}}],
                          "usage": {"prompt_tokens": 80, "completion_tokens": 20, "total_tokens": 100}
                        }
                        """, APPLICATION_JSON));

        var resA = client.generateCode("Compute GCD", "Solution", "qwen2.5-coder:3b", 0.2, null, "A", "strategy");
        assertEquals("strategy-readable-v1", resA.promptTemplateVersion());
        assertEquals("readable", resA.strategyLabel());
        assertEquals("stop", resA.finishReason());
        assertEquals("chatcmpl-local-1", resA.requestId());
        assertEquals("qwen2.5-coder:3b", resA.returnedModel());
        assertEquals(100, resA.totalTokens());
        server.verify();
    }

    @Test
    void contractTestHandlesMissingModel404AndMalformedEmptyChoices() {
        URI endpoint = URI.create("http://127.0.0.1:11434/v1/chat/completions");
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new OpenAiCompatibleLlmClient(builder, endpoint, "", ExecutionMode.OLLAMA, 0, 0L, 1536, "strategy");

        server.expect(requestTo(endpoint)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        var err404 = assertThrows(IllegalStateException.class, () ->
                client.generateCode("Test", "Solution", "missing:model", 0.2, null, "A"));
        assertTrue(err404.getMessage().contains("404"));
        server.verify();

        server.reset();
        server.expect(requestTo(endpoint)).andRespond(withSuccess("{\"choices\":[]}", APPLICATION_JSON));
        assertThrows(IllegalStateException.class, () ->
                client.generateCode("Test", "Solution", "qwen2.5-coder:3b", 0.2, null, "A"));
        server.verify();
    }

    @Test
    void demoCatalogDoesNotLooseKeywordMatchUnrelatedPrompts() {
        assertTrue(DemoProblemCatalog.matchPrompt("Compute the sum of GCD values for two integers", null).isEmpty());
        assertTrue(DemoProblemCatalog.matchPrompt("Sort a graph topologically", null).isEmpty());
        assertTrue(DemoProblemCatalog.matchPrompt(
                "Read a single non-negative integer N from stdin and print the sum of all integers from 1 through N.", null).isPresent());
    }

    @Test
    void codeExtractorSeparatesExtractionFailuresFromCompilation() {
        var extractor = new CodeExtractor();
        var empty = extractor.extractChecked("   ", "java");
        assertFalse(empty.success());

        var truncated = extractor.extractChecked("```java\npublic class Solution { public static void main(", "java");
        assertFalse(truncated.success());
        assertTrue(truncated.failureReason().toLowerCase().contains("unclosed"));

        var noClass = extractor.extractChecked("Sure! Here is how you solve it mathematically.", "java");
        assertFalse(noClass.success());

        var multi = extractor.extractChecked("```java\npublic class A {}\n```\n```java\npublic class B {}\n```", "java");
        assertTrue(multi.success());
        assertTrue(multi.ambiguous());
    }

    @Test
    void duplicateDetectorNormalizesWhitespaceOnlyWithoutEditingSource() {
        String a = "public class Solution {\n  public static void main(String[] args) {}\n}";
        String b = "public class Solution {\r\n\r\n    public static void main(String[] args) {}\r\n}";
        assertTrue(DuplicateDetector.areDuplicates(a, b));
        assertFalse(DuplicateDetector.areDuplicates(a, "public class Solution { int x = 1; }"));
    }

    @Test
    void passAtKExactFormulaMatchesReferenceValue() {
        // Mandatory requirement: n=5, c=2, k=2 => 1 - C(3,2)/C(5,2) = 1 - 3/10 = 0.7
        assertEquals(0.7, PassAtKCalculator.estimate(5, 2, 2));
        assertEquals(0.4, PassAtKCalculator.estimate(5, 2, 1));
        assertEquals(1.0, PassAtKCalculator.estimate(5, 4, 2));
        assertEquals(0.0, PassAtKCalculator.estimate(5, 0, 2));
        assertNull(PassAtKCalculator.estimate(2, 1, 3));
        assertNotNull(PassAtKCalculator.estimate(100, 50, 10));
    }

    @Test
    void outputComparatorPreservesLeadingSpacesAndSupportsModes() {
        assertFalse(OutputComparator.matches("  abc", "abc", OutputComparator.ComparisonMode.NORMALIZED, null));
        assertTrue(OutputComparator.matches("abc   \r\n", "abc\n", OutputComparator.ComparisonMode.NORMALIZED, null));
        assertFalse(OutputComparator.matches("abc   \n", "abc\n", OutputComparator.ComparisonMode.EXACT, null));
        assertTrue(OutputComparator.matches("", "", OutputComparator.ComparisonMode.EXACT, null));
        assertTrue(OutputComparator.matches("3.14159", "3.1415905", OutputComparator.ComparisonMode.NUMERIC_TOLERANCE, 1e-5));
        assertFalse(OutputComparator.matches("3.14", "3.15", OutputComparator.ComparisonMode.NUMERIC_TOLERANCE, 1e-5));
    }

    @Test
    void groupedExportSplitIsDeterministic() {
        String s1 = JsonlExportService.assignSplit("arrays-two-pointer");
        String s2 = JsonlExportService.assignSplit("arrays-two-pointer");
        assertEquals(s1, s2);
        assertTrue(s1.equals("train") || s1.equals("val") || s1.equals("test"));
    }
}
