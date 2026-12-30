package com.evalengine.worker;

import javax.lang.model.SourceVersion;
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
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/**
 * Compiles and executes untrusted Java source inside disposable temp workspaces with
 * strict CPU/memory/heap/output/time limits, cleared environment, and process-tree cleanup.
 */
public final class WorkerRunner {

    private static final Pattern SAFE_CLASS_NAME = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{0,63}$");
    private static final Set<String> RESTRICTED_IDENTIFIERS = Set.of(
            "_", "var", "yield", "record", "sealed", "permits"
    );
    private static final int MAX_SOURCE_BYTES = 128 * 1024;
    private static final int MAX_TEST_CASES = 25;
    private static final int MAX_STDIN_BYTES = 32 * 1024;
    private static final int MIN_TIMEOUT_SECONDS = 1;
    private static final int MAX_TIMEOUT_SECONDS = 15;
    private static final int MIN_OUTPUT_BYTES = 1024;
    private static final int MAX_ALLOWED_OUTPUT_BYTES = 256 * 1024;

    private final Path workRoot;
    private final Semaphore concurrencyLimiter;
    private final Semaphore compileLimiter = new Semaphore(1, true);
    private final int maxConcurrency;
    private final int defaultCompileTimeoutSeconds;
    private final int defaultExecTimeoutSeconds;
    private final int defaultMaxOutputBytes;
    private final int maxHeapMb;

    public WorkerRunner(Path workRoot, int maxConcurrency, int defaultCompileTimeoutSeconds,
                        int defaultExecTimeoutSeconds, int defaultMaxOutputBytes, int maxHeapMb) {
        this.workRoot = workRoot;
        this.maxConcurrency = Math.max(1, maxConcurrency);
        this.concurrencyLimiter = new Semaphore(this.maxConcurrency, true);
        this.defaultCompileTimeoutSeconds = clamp(defaultCompileTimeoutSeconds, MIN_TIMEOUT_SECONDS, MAX_TIMEOUT_SECONDS);
        this.defaultExecTimeoutSeconds = clamp(defaultExecTimeoutSeconds, MIN_TIMEOUT_SECONDS, MAX_TIMEOUT_SECONDS);
        this.defaultMaxOutputBytes = clamp(defaultMaxOutputBytes, MIN_OUTPUT_BYTES, MAX_ALLOWED_OUTPUT_BYTES);
        this.maxHeapMb = clamp(maxHeapMb, 32, 256);
    }

    public int maxConcurrency() {
        return maxConcurrency;
    }

    public int availableSlots() {
        return concurrencyLimiter.availablePermits();
    }

    public WorkerResponse execute(WorkerRequest request) throws BusyException {
        if (request == null || request.sourceCode() == null || request.sourceCode().isBlank()) {
            return WorkerResponse.error(false, "COMPILATION_ERROR", "Source code is required.");
        }
        if (request.sourceCode().getBytes(StandardCharsets.UTF_8).length > MAX_SOURCE_BYTES) {
            return WorkerResponse.error(false, "COMPILATION_ERROR", "Source code exceeds maximum allowed size (128 KiB).");
        }
        String className = request.className();
        if (!isSafeClassName(className)) {
            return WorkerResponse.error(false, "COMPILATION_ERROR", "Invalid Java class name.");
        }
        List<TestCasePayload> testCases = request.testCases() == null ? List.of() : request.testCases();
        if (testCases.size() > MAX_TEST_CASES) {
            return WorkerResponse.error(false, "COMPILATION_ERROR", "Too many test cases (maximum " + MAX_TEST_CASES + ").");
        }

        boolean acquired;
        try {
            acquired = concurrencyLimiter.tryAcquire(2, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return WorkerResponse.error(false, "EXECUTION_UNAVAILABLE", "Execution worker was interrupted.");
        }
        if (!acquired) {
            throw new BusyException("Sandbox worker concurrency limit reached. Retry shortly.");
        }

        int compileTimeout = Math.min(defaultCompileTimeoutSeconds, clamp(
                request.compileTimeoutSeconds() != null ? request.compileTimeoutSeconds() : defaultCompileTimeoutSeconds,
                MIN_TIMEOUT_SECONDS, MAX_TIMEOUT_SECONDS));
        int execTimeout = Math.min(defaultExecTimeoutSeconds, clamp(
                request.execTimeoutSeconds() != null ? request.execTimeoutSeconds() : defaultExecTimeoutSeconds,
                MIN_TIMEOUT_SECONDS, MAX_TIMEOUT_SECONDS));
        int maxOutput = Math.min(defaultMaxOutputBytes, clamp(
                request.maxOutputBytes() != null ? request.maxOutputBytes() : defaultMaxOutputBytes,
                MIN_OUTPUT_BYTES, MAX_ALLOWED_OUTPUT_BYTES));

        Path workspace = null;
        try {
            Files.createDirectories(workRoot);
            workspace = Files.createTempDirectory(workRoot, "eval-");
            Path sourceFile = workspace.resolve(className + ".java");
            Files.writeString(sourceFile, request.sourceCode(), StandardCharsets.UTF_8);

            List<String> compileCmd = List.of(
                    jdkTool("javac"),
                    "-encoding", "UTF-8",
                    "-proc:none",
                    "-J-Xmx" + maxHeapMb + "m",
                    "-J-XX:+UseSerialGC",
                    "-J-XX:TieredStopAtLevel=1",
                    "-J-XX:ActiveProcessorCount=1",
                    "-d", workspace.toString(),
                    sourceFile.getFileName().toString()
            );
            ProcessOutcome compilation;
            long compileStart;
            boolean compileAcquired = compileLimiter.tryAcquire(
                    Math.max(5, maxConcurrency * compileTimeout + 5), TimeUnit.SECONDS);
            if (!compileAcquired) {
                throw new BusyException("Compiler queue is busy. Retry shortly.");
            }
            try {
                compileStart = System.nanoTime();
                compilation = runProcess(workspace, compileCmd, "", compileTimeout, maxOutput);
            } finally {
                compileLimiter.release();
            }
            long compilationTimeMs = elapsedMillis(compileStart);

            if (compilation.timedOut()) {
                return new WorkerResponse(false, false, false, "TIME_LIMIT_EXCEEDED",
                        "", "Compilation timed out after " + compileTimeout + " seconds.",
                        compilationTimeMs, 0, List.of(), 0, testCases.size());
            }
            if (compilation.outputExceeded()) {
                return new WorkerResponse(false, false, false, "OUTPUT_LIMIT_EXCEEDED",
                        "", "Compiler output exceeded maximum allowed size (" + maxOutput + " bytes).",
                        compilationTimeMs, 0, List.of(), 0, testCases.size());
            }
            if (compilation.exitCode() != 0) {
                return new WorkerResponse(false, false, false, "COMPILATION_ERROR",
                        "", errorOrFallback(compilation, "Compilation failed"),
                        compilationTimeMs, 0, List.of(), 0, testCases.size());
            }

            List<String> runCmd = List.of(
                    jdkTool("java"),
                    "-Xmx" + maxHeapMb + "m",
                    "-Xms16m",
                    "-XX:+UseSerialGC",
                    "-XX:ActiveProcessorCount=1",
                    "-Dfile.encoding=UTF-8",
                    "-Djava.io.tmpdir=" + workspace,
                    "-Duser.home=" + workspace,
                    "-cp", workspace.toString(),
                    className
            );

            if (testCases.isEmpty()) {
                return runWithoutTests(workspace, runCmd, execTimeout, maxOutput, compilationTimeMs);
            }
            return runWithTestCases(workspace, runCmd, testCases, execTimeout, maxOutput, compilationTimeMs);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return WorkerResponse.error(false, "EXECUTION_UNAVAILABLE", "Sandbox execution interrupted.");
        } catch (IOException exception) {
            return WorkerResponse.error(false, "EXECUTION_UNAVAILABLE", "Sandbox I/O error: " + exception.getMessage());
        } finally {
            if (workspace != null) {
                deleteWorkspace(workspace);
            }
            concurrencyLimiter.release();
        }
    }

    private WorkerResponse runWithoutTests(Path workspace, List<String> runCmd, int execTimeout,
                                           int maxOutput, long compilationTimeMs)
            throws IOException, InterruptedException {
        long start = System.nanoTime();
        ProcessOutcome run = runProcess(workspace, runCmd, "", execTimeout, maxOutput);
        long elapsed = elapsedMillis(start);

        if (run.timedOut()) {
            return new WorkerResponse(true, false, false, "TIME_LIMIT_EXCEEDED",
                    run.stdout(), "Execution timed out after " + execTimeout + " seconds.",
                    compilationTimeMs, elapsed, List.of(), 0, 0);
        }
        if (run.outputExceeded()) {
            return new WorkerResponse(true, false, false, "OUTPUT_LIMIT_EXCEEDED",
                    run.stdout(), "Output exceeded maximum allowed size (" + maxOutput + " bytes).",
                    compilationTimeMs, elapsed, List.of(), 0, 0);
        }
        if (run.exitCode() != 0) {
            return new WorkerResponse(true, false, false, "RUNTIME_ERROR",
                    run.stdout(), errorOrFallback(run, "Execution failed"),
                    compilationTimeMs, elapsed, List.of(), 0, 0);
        }
        return new WorkerResponse(true, true, false, "UNVERIFIED",
                run.stdout(), "", compilationTimeMs, elapsed, List.of(), 0, 0);
    }

    private WorkerResponse runWithTestCases(Path workspace, List<String> runCmd,
                                            List<TestCasePayload> testCases, int execTimeout,
                                            int maxOutput, long compilationTimeMs)
            throws IOException, InterruptedException {
        List<TestCaseOutcome> outcomes = new ArrayList<>(testCases.size());
        long totalExecMs = 0;
        int passedCount = 0;
        boolean allExecutedCleanly = true;
        String firstStdout = "";
        String firstError = "";
        String overallStatus = "PASSED";

        for (int i = 0; i < testCases.size(); i++) {
            TestCasePayload tc = testCases.get(i);
            if (tc == null) {
                outcomes.add(new TestCaseOutcome(i, "Test #" + (i + 1), "", "", "", false, "RUNTIME_ERROR", "Null test case entry.", 0));
                allExecutedCleanly = false;
                overallStatus = escalateStatus(overallStatus, "RUNTIME_ERROR");
                continue;
            }
            String stdin = tc.stdin() == null ? "" : tc.stdin();
            if (stdin.getBytes(StandardCharsets.UTF_8).length > MAX_STDIN_BYTES) {
                outcomes.add(new TestCaseOutcome(tc.ordinalIndex(), tc.name(), stdin, tc.expectedOutput(),
                        "", false, "RUNTIME_ERROR", "Test case stdin exceeds maximum size (32 KiB).", 0));
                allExecutedCleanly = false;
                if ("PASSED".equals(overallStatus)) {
                    overallStatus = "RUNTIME_ERROR";
                    firstError = "Test case stdin exceeds maximum size (32 KiB).";
                }
                continue;
            }

            long start = System.nanoTime();
            ProcessOutcome run = runProcess(workspace, runCmd, stdin, execTimeout, maxOutput);
            long elapsed = elapsedMillis(start);
            totalExecMs += elapsed;

            if (i == 0) {
                firstStdout = run.stdout();
            }

            if (run.timedOut()) {
                String msg = "Execution timed out after " + execTimeout + " seconds.";
                outcomes.add(new TestCaseOutcome(tc.ordinalIndex(), tc.name(), stdin, tc.expectedOutput(),
                        run.stdout(), false, "TIME_LIMIT_EXCEEDED", msg, elapsed));
                allExecutedCleanly = false;
                overallStatus = escalateStatus(overallStatus, "TIME_LIMIT_EXCEEDED");
                if (firstError.isEmpty()) {
                    firstError = "Test " + label(tc, i) + ": " + msg;
                }
            } else if (run.outputExceeded()) {
                String msg = "Output exceeded maximum allowed size (" + maxOutput + " bytes).";
                outcomes.add(new TestCaseOutcome(tc.ordinalIndex(), tc.name(), stdin, tc.expectedOutput(),
                        run.stdout(), false, "OUTPUT_LIMIT_EXCEEDED", msg, elapsed));
                allExecutedCleanly = false;
                overallStatus = escalateStatus(overallStatus, "OUTPUT_LIMIT_EXCEEDED");
                if (firstError.isEmpty()) {
                    firstError = "Test " + label(tc, i) + ": " + msg;
                }
            } else if (run.exitCode() != 0) {
                String msg = errorOrFallback(run, "Execution failed");
                outcomes.add(new TestCaseOutcome(tc.ordinalIndex(), tc.name(), stdin, tc.expectedOutput(),
                        run.stdout(), false, "RUNTIME_ERROR", msg, elapsed));
                allExecutedCleanly = false;
                overallStatus = escalateStatus(overallStatus, "RUNTIME_ERROR");
                if (firstError.isEmpty()) {
                    firstError = "Test " + label(tc, i) + ": " + msg;
                }
            } else if (OutputComparator.matches(tc.expectedOutput(), run.stdout())) {
                passedCount++;
                outcomes.add(new TestCaseOutcome(tc.ordinalIndex(), tc.name(), stdin, tc.expectedOutput(),
                        run.stdout(), true, "PASSED", "", elapsed));
            } else {
                outcomes.add(new TestCaseOutcome(tc.ordinalIndex(), tc.name(), stdin, tc.expectedOutput(),
                        run.stdout(), false, "WRONG_ANSWER", "Actual output did not match expected output.", elapsed));
                overallStatus = escalateStatus(overallStatus, "WRONG_ANSWER");
                if (firstError.isEmpty()) {
                    firstError = "Test " + label(tc, i) + ": output mismatch.";
                }
            }
        }

        boolean allPassed = passedCount == testCases.size();
        return new WorkerResponse(true, allExecutedCleanly, allPassed, overallStatus,
                firstStdout, firstError, compilationTimeMs, totalExecMs, outcomes, passedCount, testCases.size());
    }

    private ProcessOutcome runProcess(Path workspace, List<String> command, String stdin,
                                      int timeoutSeconds, int maxOutputBytes)
            throws IOException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder(command).directory(workspace.toFile());
        // Strip every inherited environment variable so no secrets or host configuration leak.
        builder.environment().clear();
        builder.environment().put("PATH", Path.of(System.getProperty("java.home"), "bin").toString());
        builder.environment().put("HOME", workspace.toString());
        builder.environment().put("TMPDIR", workspace.toString());
        builder.environment().put("LANG", "C.UTF-8");

        Process process = builder.start();
        AtomicBoolean outputExceeded = new AtomicBoolean(false);
        AtomicBoolean stdoutOverflow = new AtomicBoolean(false);
        AtomicBoolean stderrOverflow = new AtomicBoolean(false);
        java.util.concurrent.atomic.AtomicInteger remainingBudget = new java.util.concurrent.atomic.AtomicInteger(maxOutputBytes);
        ByteArrayOutputStream stdoutBuf = new ByteArrayOutputStream(Math.min(4096, maxOutputBytes));
        ByteArrayOutputStream stderrBuf = new ByteArrayOutputStream(Math.min(4096, maxOutputBytes));

        Thread stdinThread = Thread.ofVirtual().start(() -> {
            try (var out = process.getOutputStream()) {
                if (stdin != null && !stdin.isEmpty()) {
                    out.write(stdin.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                }
            } catch (IOException ignored) {
                // Target process may terminate before reading all stdin.
            }
        });

        Thread stdoutThread = Thread.ofVirtual().start(
                () -> drainBounded(process.getInputStream(), stdoutBuf, remainingBudget, outputExceeded, stdoutOverflow, process));
        Thread stderrThread = Thread.ofVirtual().start(
                () -> drainBounded(process.getErrorStream(), stderrBuf, remainingBudget, outputExceeded, stderrOverflow, process));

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
            if (stdoutOverflow.get()) {
                stdout = stdout + "\n[output truncated]";
            }
            if (stderrOverflow.get()) {
                stderr = stderr + "\n[output truncated]";
            }
            int exitCode = timedOut ? -1 : process.exitValue();
            return new ProcessOutcome(exitCode, timedOut, outputExceeded.get(), stdout, stderr);
        } finally {
            if (process.isAlive()) {
                terminate(process);
            }
        }
    }

    private void drainBounded(InputStream input, ByteArrayOutputStream buffer,
                              java.util.concurrent.atomic.AtomicInteger remainingBudget,
                              AtomicBoolean exceeded, AtomicBoolean streamOverflow, Process process) {
        byte[] chunk = new byte[4096];
        try (input) {
            int read;
            while ((read = input.read(chunk)) != -1) {
                int remaining = remainingBudget.get();
                if (read > remaining) {
                    if (remaining > 0) {
                        buffer.write(chunk, 0, remaining);
                        remainingBudget.set(0);
                    }
                    streamOverflow.set(true);
                    exceeded.set(true);
                    killTreeAsync(process);
                    return;
                }
                remainingBudget.addAndGet(-read);
                buffer.write(chunk, 0, read);
            }
        } catch (IOException ignored) {
            // Stream closed when process terminated.
        }
    }

    private void killTreeAsync(Process process) {
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
    }

    private void terminate(Process process) throws InterruptedException {
        List<ProcessHandle> descendants = process.descendants().toList();
        process.destroyForcibly();
        descendants.forEach(ProcessHandle::destroyForcibly);
        process.waitFor(1, TimeUnit.SECONDS);
    }

    private static String escalateStatus(String current, String next) {
        int currRank = statusRank(current);
        int nextRank = statusRank(next);
        return nextRank > currRank ? next : current;
    }

    private static int statusRank(String status) {
        return switch (status) {
            case "OUTPUT_LIMIT_EXCEEDED" -> 4;
            case "TIME_LIMIT_EXCEEDED" -> 3;
            case "RUNTIME_ERROR" -> 2;
            case "WRONG_ANSWER" -> 1;
            default -> 0;
        };
    }

    private static String label(TestCasePayload tc, int index) {
        return tc.name() != null && !tc.name().isBlank() ? tc.name() : "#" + (index + 1);
    }

    public static boolean isSafeClassName(String className) {
        return className != null
                && SAFE_CLASS_NAME.matcher(className).matches()
                && SourceVersion.isIdentifier(className)
                && !SourceVersion.isKeyword(className, SourceVersion.RELEASE_21)
                && !RESTRICTED_IDENTIFIERS.contains(className);
    }

    private String errorOrFallback(ProcessOutcome result, String label) {
        return result.stderr().isBlank() ? label + " with exit code " + result.exitCode() + "." : result.stderr();
    }

    private String jdkTool(String name) {
        Path bin = Path.of(System.getProperty("java.home"), "bin");
        Path executable = bin.resolve(name);
        return (Files.isRegularFile(executable) ? executable : bin.resolve(name + ".exe")).toString();
    }

    private static long elapsedMillis(long startNanos) {
        return startNanos == 0 ? 0 : TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static void deleteWorkspace(Path workspace) {
        try {
            Files.walkFileTree(workspace, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    try {
                        var file = dir.toFile();
                        file.setReadable(true, true);
                        file.setWritable(true, true);
                        file.setExecutable(true, true);
                    } catch (Exception ignored) {
                        // Best-effort owner permission restoration before cleanup.
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    if (!attrs.isSymbolicLink()) {
                        file.toFile().setWritable(true, true);
                    }
                    Files.deleteIfExists(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                    if (exc != null) {
                        throw exc;
                    }
                    Files.deleteIfExists(dir);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException ex) {
            System.err.println("WARNING: Failed to clean sandbox workspace " + workspace + ": " + ex.getMessage());
        }
    }

    private record ProcessOutcome(int exitCode, boolean timedOut, boolean outputExceeded, String stdout, String stderr) {
    }

    public static final class BusyException extends Exception {
        public BusyException(String message) {
            super(message);
        }
    }

    public record TestCasePayload(int ordinalIndex, String name, String stdin, String expectedOutput) {
    }

    public record WorkerRequest(
            String sourceCode,
            String className,
            Integer compileTimeoutSeconds,
            Integer execTimeoutSeconds,
            Integer maxOutputBytes,
            List<TestCasePayload> testCases
    ) {
    }

    public record TestCaseOutcome(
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

    public record WorkerResponse(
            boolean compiled,
            boolean executionSucceeded,
            boolean passed,
            String correctnessStatus,
            String stdout,
            String errorMessage,
            long compilationTimeMs,
            long executionTimeMs,
            List<TestCaseOutcome> testResults,
            int passedTestCount,
            int totalTestCount
    ) {
        static WorkerResponse error(boolean compiled, String status, String message) {
            return new WorkerResponse(compiled, false, false, status, "", message, 0, 0, List.of(), 0, 0);
        }
    }
}
