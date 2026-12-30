package com.evalengine.service.sandbox;

import com.evalengine.config.AppProperties;
import com.evalengine.dto.ExecutionResult;
import com.evalengine.dto.TestCaseDto;
import com.evalengine.model.CorrectnessStatus;
import com.evalengine.service.llm.DemoProblemCatalog;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Fail-closed execution client used when the isolated {@code sandbox-worker} is disabled
 * or unavailable ({@code eval.sandbox.mode=disabled|demo-only}).
 *
 * <p>Never executes arbitrary generated code on the application host.
 */
@Service
@ConditionalOnExpression("'${eval.sandbox.mode:disabled}' != 'worker' && '${eval.sandbox.mode:disabled}' != 'local-unsafe'")
public class DisabledSandboxClient implements CodeExecutionClient {

    private final String mode;

    public DisabledSandboxClient(AppProperties properties) {
        this.mode = properties.sandbox() != null && properties.sandbox().mode() != null
                ? properties.sandbox().mode()
                : "disabled";
    }

    @Override
    public ExecutionResult execute(String sourceCode, String className, List<TestCaseDto.TestCaseInput> testCases) {
        int totalTests = testCases == null ? 0 : testCases.size();
        if ("demo-only".equalsIgnoreCase(mode) && DemoProblemCatalog.isTrustedDemoSource(sourceCode, className)) {
            return new ExecutionResult(
                    false, false, false, CorrectnessStatus.EXECUTION_UNAVAILABLE,
                    "",
                    "Isolated execution worker is not running. Trusted demo fixture was verified by SHA-256 hash; start the sandbox-worker container (via Docker Compose) to compile and run test cases.",
                    0, 0, List.of(), 0, totalTests
            );
        }
        return new ExecutionResult(
                false, false, false, CorrectnessStatus.EXECUTION_UNAVAILABLE,
                "",
                "Isolated code execution worker is disabled or unavailable. Arbitrary generated code is never executed on the application host.",
                0, 0, List.of(), 0, totalTests
        );
    }

    @Override
    public HealthStatus checkHealth() {
        return new HealthStatus(false, mode,
                "Isolated execution worker is not configured. Start the sandbox-worker service (EVAL_SANDBOX_MODE=worker) to compile and test Java code safely.");
    }
}
