package com.evalengine.service.sandbox;

import com.evalengine.config.AppProperties;
import com.evalengine.dto.ExecutionResult;
import com.evalengine.dto.TestCaseDto;
import com.evalengine.model.CorrectnessStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Delegates untrusted Java compilation and test-case execution to the isolated
 * {@code sandbox-worker} container over an internal-only Docker network.
 *
 * <p>Fails closed: if the worker is unreachable or errors, returns {@code EXECUTION_UNAVAILABLE}
 * and never falls back to running generated code on the application host.
 */
@Service
@ConditionalOnProperty(prefix = "eval.sandbox", name = "mode", havingValue = "worker")
public class RemoteSandboxWorkerClient implements CodeExecutionClient {

    private static final Logger log = LoggerFactory.getLogger(RemoteSandboxWorkerClient.class);

    private final RestClient client;
    private final URI executeUri;
    private final URI healthUri;
    private final String workerToken;
    private final int compileTimeoutSeconds;
    private final int execTimeoutSeconds;
    private final int maxOutputBytes;

    public RemoteSandboxWorkerClient(AppProperties properties) {
        var s = properties.sandbox();
        String baseUrl = s.workerUrl().replaceAll("/+$", "");
        this.executeUri = URI.create(baseUrl + "/execute");
        this.healthUri = URI.create(baseUrl + "/health");
        this.workerToken = s.workerToken() == null ? "" : s.workerToken();
        this.compileTimeoutSeconds = s.compileTimeoutSeconds();
        this.execTimeoutSeconds = s.execTimeoutSeconds();
        this.maxOutputBytes = s.maxOutputBytes();

        int maxWaitSec = Math.max(20, (compileTimeoutSeconds + execTimeoutSeconds * 25) + 10);
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(Math.min(maxWaitSec, 180)));
        this.client = RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public ExecutionResult execute(String sourceCode, String className, List<TestCaseDto.TestCaseInput> testCases) {
        var cases = testCases == null ? List.<WorkerTestCase>of()
                : java.util.stream.IntStream.range(0, testCases.size())
                .mapToObj(i -> {
                    var tc = testCases.get(i);
                    return new WorkerTestCase(
                            i,
                            tc.name() != null && !tc.name().isBlank() ? tc.name() : "Test #" + (i + 1),
                            tc.stdin() == null ? "" : tc.stdin(),
                            tc.expectedOutput() == null ? "" : tc.expectedOutput()
                    );
                }).toList();

        var request = new WorkerRequest(sourceCode, className, compileTimeoutSeconds, execTimeoutSeconds, maxOutputBytes, cases);
        try {
            var spec = client.post()
                    .uri(executeUri)
                    .contentType(MediaType.APPLICATION_JSON);
            if (!workerToken.isBlank()) {
                spec = spec.header("X-Worker-Token", workerToken);
            }
            WorkerResponse res = spec.body(request).retrieve().body(WorkerResponse.class);
            if (res == null) {
                return unavailable("Execution worker returned an empty response.", cases.size());
            }
            var mappedTests = res.testResults() == null ? List.<ExecutionResult.TestCaseExecution>of()
                    : res.testResults().stream()
                    .map(t -> new ExecutionResult.TestCaseExecution(
                            t.ordinalIndex(),
                            t.name(),
                            t.stdin(),
                            t.expectedOutput(),
                            t.actualOutput(),
                            t.passed(),
                            parseStatus(t.status()),
                            t.errorMessage(),
                            t.executionTimeMs()
                    )).toList();
            return new ExecutionResult(
                    res.compiled(),
                    res.executionSucceeded(),
                    res.passed(),
                    parseStatus(res.correctnessStatus()),
                    res.stdout() == null ? "" : res.stdout(),
                    res.errorMessage() == null ? "" : res.errorMessage(),
                    res.compilationTimeMs(),
                    res.executionTimeMs(),
                    mappedTests,
                    res.passedTestCount(),
                    res.totalTestCount()
            );
        } catch (Exception exception) {
            log.warn("Isolated sandbox worker call failed: {}", exception.getMessage());
            return unavailable("Isolated execution worker is unavailable. Untrusted execution has been blocked.", cases.size());
        }
    }

    @Override
    public HealthStatus checkHealth() {
        try {
            var res = client.get().uri(healthUri).retrieve().body(Map.class);
            boolean up = res != null && "UP".equalsIgnoreCase(String.valueOf(res.get("status")));
            return up
                    ? new HealthStatus(true, "worker", "Isolated sandbox worker container is healthy.")
                    : new HealthStatus(false, "worker", "Sandbox worker reported unhealthy status.");
        } catch (Exception exception) {
            return new HealthStatus(false, "worker", "Sandbox worker is unreachable. Untrusted code execution is disabled.");
        }
    }

    private static ExecutionResult unavailable(String message, int totalTests) {
        return new ExecutionResult(false, false, false, CorrectnessStatus.EXECUTION_UNAVAILABLE,
                "", message, 0, 0, List.of(), 0, totalTests);
    }

    private static CorrectnessStatus parseStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return CorrectnessStatus.EXECUTION_UNAVAILABLE;
        }
        try {
            return CorrectnessStatus.valueOf(raw);
        } catch (IllegalArgumentException ignored) {
            return CorrectnessStatus.EXECUTION_UNAVAILABLE;
        }
    }

    private record WorkerTestCase(int ordinalIndex, String name, String stdin, String expectedOutput) {
    }

    private record WorkerRequest(
            String sourceCode,
            String className,
            int compileTimeoutSeconds,
            int execTimeoutSeconds,
            int maxOutputBytes,
            List<WorkerTestCase> testCases
    ) {
    }

    private record WorkerTestOutcome(
            int ordinalIndex,
            String name,
            String stdin,
            String expectedOutput,
            String actualOutput,
            boolean passed,
            String status,
            String errorMessage,
            long executionTimeMs
    ) {
    }

    private record WorkerResponse(
            boolean compiled,
            boolean executionSucceeded,
            boolean passed,
            String correctnessStatus,
            String stdout,
            String errorMessage,
            long compilationTimeMs,
            long executionTimeMs,
            List<WorkerTestOutcome> testResults,
            int passedTestCount,
            int totalTestCount
    ) {
    }
}
