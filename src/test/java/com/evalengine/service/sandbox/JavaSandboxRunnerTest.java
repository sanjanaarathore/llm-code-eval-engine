package com.evalengine.service.sandbox;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JavaSandboxRunnerTest {

    private final JavaSandboxRunner runner = new JavaSandboxRunner();

    @Test
    void runsValidProgramAndCapturesStdout() {
        var result = runner.run("""
                public class Main {
                    public static void main(String[] args) {
                        System.out.println("Hello from Java");
                    }
                }
                """, "Main");

        assertTrue(result.compiled(), result.errorMessage());
        assertTrue(result.passed(), result.errorMessage());
        assertEquals("Hello from Java" + System.lineSeparator(), result.stdout());
        assertEquals("", result.errorMessage());
    }

    @Test
    void returnsCompilerDiagnosticsForSyntaxError() {
        var result = runner.run("public class Main { int value = ; }", "Main");

        assertFalse(result.compiled());
        assertFalse(result.passed());
        assertEquals("", result.stdout());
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
        assertFalse(result.passed());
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
        assertEquals("Execution timed out after 5 seconds.", result.errorMessage());
        assertTrue(result.executionTimeMs() >= 5_000);
    }

    @Test
    void rejectsClassNamesThatAreNotSimpleJavaIdentifiers() {
        var result = runner.run("public class Main {}", "../Main");

        assertFalse(result.compiled());
        assertFalse(result.passed());
        assertEquals("Invalid Java class name.", result.errorMessage());
    }
}
