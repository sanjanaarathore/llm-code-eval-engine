package com.evalengine.service.sandbox;

import com.evalengine.dto.TestCaseDto;
import com.evalengine.model.CorrectnessStatus;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JavaSandboxRunnerTest {

    private final JavaSandboxRunner runner = new JavaSandboxRunner();

    @Test
    void runsValidProgramWithoutTestsAsUnverified() {
        var result = runner.run("""
                public class Main {
                    public static void main(String[] args) {
                        System.out.println("Hello from Java");
                    }
                }
                """, "Main");

        assertTrue(result.compiled(), result.errorMessage());
        assertTrue(result.executionSucceeded(), result.errorMessage());
        assertFalse(result.passed());
        assertEquals(CorrectnessStatus.UNVERIFIED, result.correctnessStatus());
        assertEquals("Hello from Java", OutputComparator.normalize(result.stdout()));
        assertEquals("", result.errorMessage());
    }

    @Test
    void evaluatesTestCasesAndDistinguishesWrongAnswer() {
        String code = """
                import java.util.Scanner;
                public class SumTwo {
                    public static void main(String[] args) {
                        Scanner sc = new Scanner(System.in);
                        System.out.println(sc.nextInt() + sc.nextInt());
                    }
                }
                """;
        var ok = runner.execute(code, "SumTwo", List.of(
                new TestCaseDto.TestCaseInput("Case 1", "3 4\n", "7"),
                new TestCaseDto.TestCaseInput("Case 2", "-5 12\n", "7")
        ));
        assertTrue(ok.compiled());
        assertTrue(ok.executionSucceeded());
        assertTrue(ok.passed());
        assertEquals(CorrectnessStatus.PASSED, ok.correctnessStatus());
        assertEquals(2, ok.passedTestCount());

        var bad = runner.execute(code, "SumTwo", List.of(
                new TestCaseDto.TestCaseInput("Correct", "3 4\n", "7"),
                new TestCaseDto.TestCaseInput("Wrong", "3 4\n", "42")
        ));
        assertTrue(bad.compiled());
        assertTrue(bad.executionSucceeded());
        assertFalse(bad.passed());
        assertEquals(CorrectnessStatus.WRONG_ANSWER, bad.correctnessStatus());
        assertEquals(1, bad.passedTestCount());
        assertEquals(CorrectnessStatus.WRONG_ANSWER, bad.testResults().get(1).status());
    }

    @Test
    void returnsCompilerDiagnosticsForSyntaxError() {
        var result = runner.run("public class Main { int value = ; }", "Main");

        assertFalse(result.compiled());
        assertFalse(result.passed());
        assertEquals(CorrectnessStatus.COMPILATION_ERROR, result.correctnessStatus());
        assertTrue(result.errorMessage().contains("error:"), result.errorMessage());
        assertEquals(0, result.executionTimeMs());
    }

    @Test
    void returnsRuntimeExceptionAndPreservesStdout() {
        var result = runner.run("""
                public class Main {
                    public static void main(String[] args) {
                        System.out.println("before failure");
                        int zero = 0;
                        System.out.println(1 / zero);
                    }
                }
                """, "Main");

        assertTrue(result.compiled(), result.errorMessage());
        assertFalse(result.executionSucceeded());
        assertFalse(result.passed());
        assertEquals(CorrectnessStatus.RUNTIME_ERROR, result.correctnessStatus());
        assertEquals("before failure", result.stdout().strip());
        assertTrue(result.errorMessage().contains("ArithmeticException"), result.errorMessage());
    }

    @Test
    void terminatesInfiniteLoopAfterFiveSeconds() {
        var result = assertTimeoutPreemptively(Duration.ofSeconds(12), () -> runner.run("""
                public class Main {
                    public static void main(String[] args) {
                        while (true) {}
                    }
                }
                """, "Main"));

        assertTrue(result.compiled(), result.errorMessage());
        assertFalse(result.passed());
        assertEquals(CorrectnessStatus.TIME_LIMIT_EXCEEDED, result.correctnessStatus());
        assertTrue(result.executionTimeMs() >= 4_900);
    }

    @Test
    void enforcesStreamingOutputLimit() {
        var limited = new JavaSandboxRunner(5, 5, 4096, 2);
        var result = assertTimeoutPreemptively(Duration.ofSeconds(10), () -> limited.run("""
                public class Flood {
                    public static void main(String[] args) {
                        while (true) {
                            System.out.println("01234567890123456789012345678901");
                        }
                    }
                }
                """, "Flood"));

        assertTrue(result.compiled());
        assertFalse(result.executionSucceeded());
        assertEquals(CorrectnessStatus.OUTPUT_LIMIT_EXCEEDED, result.correctnessStatus());
        assertTrue(result.stdout().contains("[output truncated]"));
    }

    @Test
    void stripsInheritedEnvironmentVariables() {
        var result = runner.run("""
                public class EnvCheck {
                    public static void main(String[] args) {
                        System.out.println(System.getenv("EVAL_LLM_API_KEY"));
                        System.out.println(System.getenv("SPRING_DATASOURCE_PASSWORD"));
                    }
                }
                """, "EnvCheck");
        assertTrue(result.compiled());
        assertEquals("null\nnull", OutputComparator.normalize(result.stdout()));
    }

    @Test
    void rejectsInvalidAndRestrictedClassNames() {
        assertEquals(CorrectnessStatus.COMPILATION_ERROR, runner.run("public class Main {}", "../Main").correctnessStatus());
        assertEquals(CorrectnessStatus.COMPILATION_ERROR, runner.run("public class var {}", "var").correctnessStatus());
        assertEquals(CorrectnessStatus.COMPILATION_ERROR, runner.run("public class _ {}", "_").correctnessStatus());
    }
}
