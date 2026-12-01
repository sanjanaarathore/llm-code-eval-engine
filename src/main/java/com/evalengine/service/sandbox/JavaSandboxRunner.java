package com.evalengine.service.sandbox;

import com.evalengine.dto.ExecutionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.lang.model.SourceVersion;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Compiles and runs standalone Java programs in temporary workspaces.
 * Child processes inherit OS permissions from the account running the service.
 */
@Service
public class JavaSandboxRunner {

    private static final Logger log = LoggerFactory.getLogger(JavaSandboxRunner.class);
    private static final long TIMEOUT_SECONDS = 5;
    private static final int MAX_CAPTURE_BYTES = 64 * 1024;

    /**
     * Compiles and runs the named Java class with a five-second timeout per process.
     * Reports compiler diagnostics, execution output, or a timeout as applicable.
     */
    public ExecutionResult run(String sourceCode, String className) {
        if (className == null || !SourceVersion.isIdentifier(className)
                || SourceVersion.isKeyword(className, SourceVersion.RELEASE_21)) {
            return new ExecutionResult(false, false, "", "Invalid Java class name.", 0);
        }

        Path workspace = null;
        boolean compiled = false;
        long executionStart = 0;
        try {
            workspace = Files.createTempDirectory("evalengine-java-");
            var sourceFile = workspace.resolve(className + ".java");
            Files.writeString(sourceFile, sourceCode, StandardCharsets.UTF_8);

            var compilation = runProcess(workspace, List.of(
                    jdkTool("javac"), "-encoding", "UTF-8", "-proc:none",
                    "-classpath", workspace.toString(), sourceFile.getFileName().toString()));
            if (compilation.timedOut()) {
                return new ExecutionResult(false, false, "", "Compilation timed out after 5 seconds.", 0);
            }
            if (compilation.exitCode() != 0) {
                return new ExecutionResult(false, false, "",
                        errorOrFallback(compilation, "Compilation failed"), 0);
            }

            compiled = true;
            executionStart = System.nanoTime();
            var execution = runProcess(workspace, List.of(jdkTool("java"), "-cp", workspace.toString(), className));
            long elapsedMs = elapsedMillis(executionStart);
            if (execution.timedOut()) {
                return new ExecutionResult(true, false, execution.stdout(),
                        "Execution timed out after 5 seconds.", elapsedMs);
            }
            boolean passed = execution.exitCode() == 0;
            return new ExecutionResult(true, passed, execution.stdout(),
                    passed ? "" : errorOrFallback(execution, "Execution failed"), elapsedMs);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return new ExecutionResult(compiled, false, "", "Java sandbox interrupted.", elapsedMillis(executionStart));
        } catch (IOException exception) {
            return new ExecutionResult(compiled, false, "",
                    "Java sandbox I/O error: " + exception.getMessage(), elapsedMillis(executionStart));
        } finally {
            if (workspace != null) {
                deleteWorkspace(workspace);
            }
        }
    }

    private ProcessResult runProcess(Path workspace, List<String> command) throws IOException, InterruptedException {
        var stdout = workspace.resolve("process.stdout");
        var stderr = workspace.resolve("process.stderr");
        var builder = new ProcessBuilder(command)
                .directory(workspace.toFile())
                .redirectOutput(stdout.toFile())
                .redirectError(stderr.toFile());
        for (String option : List.of("JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVAC_OPTIONS")) {
            builder.environment().remove(option);
        }

        var process = builder.start();
        try {
            process.getOutputStream().close();
            boolean ended = process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!ended) {
                terminate(process);
                return new ProcessResult(-1, true, readOutput(stdout), "");
            }
            return new ProcessResult(process.exitValue(), false, readOutput(stdout), readOutput(stderr));
        } finally {
            if (process.isAlive()) {
                terminate(process);
            }
        }
    }

    private void terminate(Process process) throws InterruptedException {
        var descendants = process.descendants().toList();
        process.destroyForcibly();
        descendants.forEach(ProcessHandle::destroyForcibly);
        process.waitFor(1, TimeUnit.SECONDS);
    }

    private String readOutput(Path path) throws IOException {
        try (var input = Files.newInputStream(path)) {
            byte[] bytes = input.readNBytes(MAX_CAPTURE_BYTES);
            var output = new String(bytes, StandardCharsets.UTF_8);
            return input.read() == -1 ? output : output + "\n[output truncated]";
        }
    }

    private String errorOrFallback(ProcessResult result, String label) {
        return result.stderr().isBlank() ? label + " with exit code " + result.exitCode() + "." : result.stderr();
    }

    private String jdkTool(String name) {
        var bin = Path.of(System.getProperty("java.home"), "bin");
        var executable = bin.resolve(name);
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
                    Files.delete(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path directory, IOException error) throws IOException {
                    if (error != null) {
                        throw error;
                    }
                    Files.delete(directory);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException exception) {
            log.warn("Could not delete Java sandbox workspace {}", workspace, exception);
        }
    }

    private record ProcessResult(int exitCode, boolean timedOut, String stdout, String stderr) {
    }
}
