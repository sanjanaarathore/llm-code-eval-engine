package com.evalengine.service.sandbox;

import com.evalengine.config.AppProperties;
import com.evalengine.dto.ExecutionResult;
import com.evalengine.dto.TestCaseDto;
import com.evalengine.model.CorrectnessStatus;
import com.evalengine.service.eval.JavaClassNameValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Local child-JVM runner used strictly for explicit unit/integration tests and opt-in local dev
 * ({@code eval.sandbox.mode=local-unsafe}). Production and Docker Compose run untrusted code in
 * the separate isolated {@code sandbox-worker} container via {@link RemoteSandboxWorkerClient}.
 */
@Service
@ConditionalOnProperty(prefix = "eval.sandbox", name = "mode", havingValue = "local-unsafe")
public class JavaSandboxRunner implements CodeExecutionClient {

    private static final Logger log = LoggerFactory.getLogger(JavaSandboxRunner.class);

    private final int compileTimeoutSeconds;
    private final int execTimeoutSeconds;
    private final int maxOutputBytes;
    private final Semaphore concurrencyLimiter;

    @Autowired
    public JavaSandboxRunner(AppProperties properties) {
        var s = properties.sandbox();
        this.compileTimeoutSeconds = Math.max(1, Math.min(15, s.compileTimeoutSeconds()));
        this.execTimeoutSeconds = Math.max(1, Math.min(15, s.execTimeoutSeconds()));
        this.maxOutputBytes = Math.max(1024, Math.min(262144, s.maxOutputBytes()));
        this.concurrencyLimiter = new Semaphore(Math.max(1, s.maxConcurrency()), true);
        log.warn("local-unsafe sandbox mode is active. Do NOT expose this configuration to untrusted users.");
    }

    /** Direct constructor for focused unit tests. */
    public JavaSandboxRunner() {
        this(5, 5, 65536, 4);
    }

    public JavaSandboxRunner(int compileTimeoutSeconds, int execTimeoutSeconds, int maxOutputBytes, int maxConcurrency) {
        this.compileTimeoutSeconds = Math.max(1, Math.min(15, compileTimeoutSeconds));
        this.execTimeoutSeconds = Math.max(1, Math.min(15, execTimeoutSeconds));
        this.maxOutputBytes = Math.max(1024, Math.min(262144, maxOutputBytes));
        this.concurrencyLimiter = new Semaphore(Math.max(1, maxConcurrency), true);
    }

    public ExecutionResult run(String sourceCode, String className) {
        return execute(sourceCode, className, List.of());
    }

    @Override
    public ExecutionResult execute(String sourceCode, String className, List<TestCaseDto.TestCaseInput> testCases) {
        if (!JavaClassNameValidator.isValid(className)) {
            return new ExecutionResult(false, false, false, CorrectnessStatus.COMPILATION_ERROR,
                    "", "Invalid Java class name.", 0, 0, List.of(), 0, 0);
        }
        if (sourceCode == null || sourceCode.isBlank()) {
            return new ExecutionResult(false, false, false, CorrectnessStatus.COMPILATION_ERROR,
                    "", "Source code is required.", 0, 0, List.of(), 0, 0);
        }

        List<TestCaseDto.TestCaseInput> cases = testCases == null ? List.of() : testCases;
        boolean acquired = false;
        Path workspace = null;
        try {
            acquired = concurrencyLimiter.tryAcquire(2, TimeUnit.SECONDS);
            if (!acquired) {
                return new ExecutionResult(false, false, false, CorrectnessStatus.EXECUTION_UNAVAILABLE,
                        "", "Sandbox concurrency limit reached.", 0, 0, List.of(), 0, cases.size());
            }

            workspace = Files.createTempDirectory("evalengine-java-");
            Path sourceFile = workspace.resolve(className + ".java");
            Files.writeString(sourceFile, sourceCode, StandardCharsets.UTF_8);

            long compileStart = System.nanoTime();
            var compilation = runProcess(workspace, List.of(
                    jdkTool("javac"), "-encoding", "UTF-8", "-proc:none",
                    "-J-Xmx128m", "-J-XX:+UseSerialGC", "-J-XX:ActiveProcessorCount=1",
                    "-d", workspace.toString(), sourceFile.getFileName().toString()),
                    "", compileTimeoutSeconds);
            long compileMs = elapsedMillis(compileStart);

            if (compilation.timedOut()) {
                return new ExecutionResult(false, false, false, CorrectnessStatus.TIME_LIMIT_EXCEEDED,
                        "", "Compilation timed out after " + compileTimeoutSeconds + " seconds.",
                        compileMs, 0, List.of(), 0, cases.size());
            }
            if (compilation.outputExceeded()) {
                return new ExecutionResult(false, false, false, CorrectnessStatus.OUTPUT_LIMIT_EXCEEDED,
                        "", "Compiler output exceeded maximum size (" + maxOutputBytes + " bytes).",
                        compileMs, 0, List.of(), 0, cases.size());
            }
            if (compilation.exitCode() != 0) {
                return new ExecutionResult(false, false, false, CorrectnessStatus.COMPILATION_ERROR,
                        "", errorOrFallback(compilation, "Compilation failed"),
                        compileMs, 0, List.of(), 0, cases.size());
            }

            List<String> runCmd = List.of(
                    jdkTool("java"), "-Xmx128m", "-Xms16m", "-XX:+UseSerialGC", "-XX:ActiveProcessorCount=1",
                    "-Dfile.encoding=UTF-8",
                    "-Djava.io.tmpdir=" + workspace,
                    "-Duser.home=" + workspace,
                    "-cp", workspace.toString(), className);

            if (cases.isEmpty()) {
                long start = System.nanoTime();
                var run = runProcess(workspace, runCmd, "", execTimeoutSeconds);
                long elapsed = elapsedMillis(start);
                if (run.timedOut()) {
                    return new ExecutionResult(true, false, false, CorrectnessStatus.TIME_LIMIT_EXCEEDED,
                            run.stdout(), "Execution timed out after " + execTimeoutSeconds + " seconds.",
                            compileMs, elapsed, List.of(), 0, 0);
                }
                if (run.outputExceeded()) {
                    return new ExecutionResult(true, false, false, CorrectnessStatus.OUTPUT_LIMIT_EXCEEDED,
                            run.stdout(), "Output exceeded maximum size (" + maxOutputBytes + " bytes).",
                            compileMs, elapsed, List.of(), 0, 0);
                }
                if (run.exitCode() != 0) {
                    return new ExecutionResult(true, false, false, CorrectnessStatus.RUNTIME_ERROR,
                            run.stdout(), errorOrFallback(run, "Execution failed"),
                            compileMs, elapsed, List.of(), 0, 0);
                }
                return new ExecutionResult(true, true, false, CorrectnessStatus.UNVERIFIED,
                        run.stdout(), "", compileMs, elapsed, List.of(), 0, 0);
            }

            return runTestCases(workspace, runCmd, cases, compileMs);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return new ExecutionResult(false, false, false, CorrectnessStatus.EXECUTION_UNAVAILABLE,
                    "", "Java sandbox interrupted.", 0, 0, List.of(), 0, cases.size());
        } catch (IOException exception) {
            return new ExecutionResult(false, false, false, CorrectnessStatus.EXECUTION_UNAVAILABLE,
                    "", "Java sandbox I/O error: " + exception.getMessage(), 0, 0, List.of(), 0, cases.size());
        } finally {
            if (workspace != null) {
                deleteWorkspace(workspace);
            }
            if (acquired) {
                concurrencyLimiter.release();
            }
        }
    }

    @Override
    public HealthStatus checkHealth() {
        return new HealthStatus(true, "local-unsafe",
                "Local child-JVM runner active (development/test only — NOT isolated for untrusted users).");
    }

    private ExecutionResult runTestCases(Path workspace, List<String> runCmd,
                                         List<TestCaseDto.TestCaseInput> cases, long compileMs)
            throws IOException, InterruptedException {
        List<ExecutionResult.TestCaseExecution> results = new ArrayList<>(cases.size());
        long totalExecMs = 0;
        int passedCount = 0;
        boolean allClean = true;
        String firstStdout = "";
        String firstError = "";
        CorrectnessStatus overall = CorrectnessStatus.PASSED;

        for (int i = 0; i < cases.size(); i++) {
            var tc = cases.get(i);
            String name = tc.name() != null && !tc.name().isBlank() ? tc.name() : "Test #" + (i + 1);
            String stdin = tc.stdin() == null ? "" : tc.stdin();

            long start = System.nanoTime();
            var run = runProcess(workspace, runCmd, stdin, execTimeoutSeconds);
            long elapsed = elapsedMillis(start);
            totalExecMs += elapsed;
            if (i == 0) {
                firstStdout = run.stdout();
            }

            if (run.timedOut()) {
                allClean = false;
                String msg = "Execution timed out after " + execTimeoutSeconds + " seconds.";
                results.add(new ExecutionResult.TestCaseExecution(i, name, stdin, tc.expectedOutput(),
                        run.stdout(), false, CorrectnessStatus.TIME_LIMIT_EXCEEDED, msg, elapsed));
                overall = escalate(overall, CorrectnessStatus.TIME_LIMIT_EXCEEDED);
                if (firstError.isEmpty()) firstError = name + ": " + msg;
            } else if (run.outputExceeded()) {
                allClean = false;
                String msg = "Output exceeded maximum size (" + maxOutputBytes + " bytes).";
                results.add(new ExecutionResult.TestCaseExecution(i, name, stdin, tc.expectedOutput(),
                        run.stdout(), false, CorrectnessStatus.OUTPUT_LIMIT_EXCEEDED, msg, elapsed));
                overall = escalate(overall, CorrectnessStatus.OUTPUT_LIMIT_EXCEEDED);
                if (firstError.isEmpty()) firstError = name + ": " + msg;
            } else if (run.exitCode() != 0) {
                allClean = false;
                String msg = errorOrFallback(run, "Execution failed");
                results.add(new ExecutionResult.TestCaseExecution(i, name, stdin, tc.expectedOutput(),
                        run.stdout(), false, CorrectnessStatus.RUNTIME_ERROR, msg, elapsed));
                overall = escalate(overall, CorrectnessStatus.RUNTIME_ERROR);
                if (firstError.isEmpty()) firstError = name + ": " + msg;
            } else if (OutputComparator.matches(tc.expectedOutput(), run.stdout())) {
                passedCount++;
                results.add(new ExecutionResult.TestCaseExecution(i, name, stdin, tc.expectedOutput(),
                        run.stdout(), true, CorrectnessStatus.PASSED, "", elapsed));
            } else {
                results.add(new ExecutionResult.TestCaseExecution(i, name, stdin, tc.expectedOutput(),
                        run.stdout(), false, CorrectnessStatus.WRONG_ANSWER, "Output mismatch.", elapsed));
                overall = escalate(overall, CorrectnessStatus.WRONG_ANSWER);
                if (firstError.isEmpty()) firstError = name + ": output mismatch.";
            }
        }

        return new ExecutionResult(true, allClean, passedCount == cases.size(), overall,
                firstStdout, firstError, compileMs, totalExecMs, results, passedCount, cases.size());
    }

    private ProcessResult runProcess(Path workspace, List<String> command, String stdin, int timeoutSeconds)
            throws IOException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder(command).directory(workspace.toFile());
        builder.environment().clear();
        builder.environment().put("PATH", Path.of(System.getProperty("java.home"), "bin").toString());
        builder.environment().put("HOME", workspace.toString());
        builder.environment().put("TMPDIR", workspace.toString());

        Process process = builder.start();
        AtomicBoolean exceeded = new AtomicBoolean(false);
        ByteArrayOutputStream stdoutBuf = new ByteArrayOutputStream(Math.min(4096, maxOutputBytes));
        ByteArrayOutputStream stderrBuf = new ByteArrayOutputStream(Math.min(4096, maxOutputBytes));

        Thread stdinThread = Thread.ofVirtual().start(() -> {
            try (var out = process.getOutputStream()) {
                if (stdin != null && !stdin.isEmpty()) {
                    out.write(stdin.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                }
            } catch (IOException ignored) {
                // Process closed stdin early.
            }
        });
        Thread stdoutThread = Thread.ofVirtual().start(
                () -> drainBounded(process.getInputStream(), stdoutBuf, maxOutputBytes, exceeded, process));
        Thread stderrThread = Thread.ofVirtual().start(
                () -> drainBounded(process.getErrorStream(), stderrBuf, maxOutputBytes, exceeded, process));

        boolean timedOut = false;
        try {
            boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            if (!finished) {
                timedOut = true;
                terminate(process);
            }
            stdoutThread.join(1000);
            stderrThread.join(1000);
            stdinThread.join(500);
            String stdout = stdoutBuf.toString(StandardCharsets.UTF_8);
            String stderr = stderrBuf.toString(StandardCharsets.UTF_8);
            if (exceeded.get()) {
                stdout = stdout + "\n[output truncated]";
            }
            return new ProcessResult(timedOut ? -1 : process.exitValue(), timedOut, exceeded.get(), stdout, stderr);
        } finally {
            if (process.isAlive()) {
                terminate(process);
            }
        }
    }

    private void drainBounded(InputStream input, ByteArrayOutputStream buffer, int maxBytes,
                              AtomicBoolean exceeded, Process process) {
        byte[] chunk = new byte[4096];
        int total = 0;
        try (input) {
            int read;
            while ((read = input.read(chunk)) != -1) {
                int remaining = maxBytes - total;
                if (read > remaining) {
                    if (remaining > 0) buffer.write(chunk, 0, remaining);
                    exceeded.set(true);
                    process.descendants().forEach(ProcessHandle::destroyForcibly);
                    process.destroyForcibly();
                    return;
                }
                buffer.write(chunk, 0, read);
                total += read;
            }
        } catch (IOException ignored) {
            // Stream closed on termination.
        }
    }

    private void terminate(Process process) throws InterruptedException {
        var descendants = process.descendants().toList();
        process.destroyForcibly();
        descendants.forEach(ProcessHandle::destroyForcibly);
        process.waitFor(1, TimeUnit.SECONDS);
    }

    private static CorrectnessStatus escalate(CorrectnessStatus curr, CorrectnessStatus next) {
        return rank(next) > rank(curr) ? next : curr;
    }

    private static int rank(CorrectnessStatus status) {
        return switch (status) {
            case OUTPUT_LIMIT_EXCEEDED -> 4;
            case TIME_LIMIT_EXCEEDED -> 3;
            case RUNTIME_ERROR -> 2;
            case WRONG_ANSWER -> 1;
            default -> 0;
        };
    }

    private String errorOrFallback(ProcessResult result, String label) {
        return result.stderr().isBlank() ? label + " with exit code " + result.exitCode() + "." : result.stderr();
    }

    private String jdkTool(String name) {
        Path bin = Path.of(System.getProperty("java.home"), "bin");
        Path executable = bin.resolve(name);
        return (Files.isRegularFile(executable) ? executable : bin.resolve(name + ".exe")).toString();
    }

    private long elapsedMillis(long start) {
        return start == 0 ? 0 : TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }

    private void deleteWorkspace(Path workspace) {
        try {
            Files.walkFileTree(workspace, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                    Files.deleteIfExists(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path directory, IOException error) throws IOException {
                    if (error != null) throw error;
                    Files.deleteIfExists(directory);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException exception) {
            log.warn("Could not delete Java sandbox workspace {}", workspace, exception);
        }
    }

    private record ProcessResult(int exitCode, boolean timedOut, boolean outputExceeded, String stdout, String stderr) {
    }
}
