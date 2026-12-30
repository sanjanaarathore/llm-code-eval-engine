package com.evalengine.worker;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkerRunnerTest {

    @TempDir
    Path tempDir;

    @Test
    void verifiesTestCasesAndDetectsWrongAnswers() throws Exception {
        var runner = new WorkerRunner(tempDir, 2, 5, 5, 65536, 128);
        String code = """
                import java.util.Scanner;
                public class Adder {
                    public static void main(String[] args) {
                        Scanner sc = new Scanner(System.in);
                        System.out.println(sc.nextInt() + sc.nextInt());
                    }
                }
                """;
        var passRes = runner.execute(new WorkerRunner.WorkerRequest(
                code, "Adder", 5, 5, 65536,
                List.of(
                        new WorkerRunner.TestCasePayload(0, "small", "2 3\n", "5"),
                        new WorkerRunner.TestCasePayload(1, "negative", "-4 10\n", "6")
                )));
        assertTrue(passRes.compiled());
        assertTrue(passRes.executionSucceeded());
        assertTrue(passRes.passed());
        assertEquals("PASSED", passRes.correctnessStatus());
        assertEquals(2, passRes.passedTestCount());

        var failRes = runner.execute(new WorkerRunner.WorkerRequest(
                code, "Adder", 5, 5, 65536,
                List.of(
                        new WorkerRunner.TestCasePayload(0, "ok", "2 3\n", "5"),
                        new WorkerRunner.TestCasePayload(1, "wrong", "2 3\n", "99")
                )));
        assertTrue(failRes.compiled());
        assertTrue(failRes.executionSucceeded());
        assertFalse(failRes.passed());
        assertEquals("WRONG_ANSWER", failRes.correctnessStatus());
        assertEquals(1, failRes.passedTestCount());
        assertEquals("WRONG_ANSWER", failRes.testResults().get(1).status());
    }

    @Test
    void enforcesOutputLimitDuringExecution() throws Exception {
        var runner = new WorkerRunner(tempDir, 2, 5, 5, 4096, 128);
        String code = """
                public class Flood {
                    public static void main(String[] args) {
                        while (true) {
                            System.out.println("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA");
                        }
                    }
                }
                """;
        var res = runner.execute(new WorkerRunner.WorkerRequest(code, "Flood", 5, 5, 4096, List.of()));
        assertTrue(res.compiled());
        assertFalse(res.executionSucceeded());
        assertFalse(res.passed());
        assertEquals("OUTPUT_LIMIT_EXCEEDED", res.correctnessStatus());
    }

    @Test
    void stripsEnvironmentVariablesFromChildProcess() throws Exception {
        var runner = new WorkerRunner(tempDir, 2, 5, 5, 65536, 128);
        String code = """
                public class EnvCheck {
                    public static void main(String[] args) {
                        System.out.println(System.getenv("EVAL_LLM_API_KEY"));
                        System.out.println(System.getenv("PATH") != null);
                    }
                }
                """;
        var res = runner.execute(new WorkerRunner.WorkerRequest(code, "EnvCheck", 5, 5, 65536, List.of()));
        assertTrue(res.compiled());
        assertTrue(res.executionSucceeded());
        assertEquals("UNVERIFIED", res.correctnessStatus());
        assertFalse(res.passed());
        assertEquals("null\ntrue", OutputComparator.normalize(res.stdout()));
    }

    @Test
    void rejectsRestrictedIdentifiers() throws Exception {
        var runner = new WorkerRunner(tempDir, 2, 5, 5, 65536, 128);
        assertFalse(WorkerRunner.isSafeClassName("var"));
        assertFalse(WorkerRunner.isSafeClassName("_"));
        assertFalse(WorkerRunner.isSafeClassName("../Main"));
        assertTrue(WorkerRunner.isSafeClassName("TwoSumSolver"));
        var res = runner.execute(new WorkerRunner.WorkerRequest("public class var {}", "var", 5, 5, 65536, List.of()));
        assertFalse(res.compiled());
        assertEquals("COMPILATION_ERROR", res.correctnessStatus());
    }

    @Test
    void workerAuthFailsClosedWhenTokenBlank() {
        assertFalse(SandboxWorkerApplication.authorized(null, "", false));
        assertFalse(SandboxWorkerApplication.authorized(null, "   ", false));
        assertTrue(SandboxWorkerApplication.authorized(null, "", true));
    }
}
