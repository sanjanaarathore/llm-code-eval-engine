package com.evalengine.service.eval;

import com.evalengine.config.AppProperties;
import com.evalengine.dto.CreateEvalRequest;
import com.evalengine.dto.EvalTaskResponse;
import com.evalengine.dto.TestCaseDto;
import com.evalengine.model.EvalTask;
import com.evalengine.model.EvalTaskStatus;
import com.evalengine.model.EvalTestCase;
import com.evalengine.model.ModelResponse;
import com.evalengine.model.TestCaseResult;
import com.evalengine.repository.EvalTaskRepository;
import com.evalengine.repository.ModelResponseRepository;
import com.evalengine.repository.UserAccountRepository;
import com.evalengine.security.UserPrincipal;
import com.evalengine.service.llm.GenerationResult;
import com.evalengine.service.llm.LlmClient;
import com.evalengine.service.sandbox.CodeExecutionClient;
import com.evalengine.service.sandbox.CodeExtractor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Coordinates the asynchronous evaluation lifecycle without holding database transactions
 * open during external LLM API calls or isolated code execution.
 *
 * <p>All cancellation flags and state transitions are scoped by {@code (taskId, attemptCount)}
 * so concurrent retries or stale completions can never clobber newer attempts.
 */
@Service
public class EvalOrchestrationService {

    private static final Logger log = LoggerFactory.getLogger(EvalOrchestrationService.class);
    private static final Set<EvalTaskStatus> IN_FLIGHT_STATUSES = Set.of(
            EvalTaskStatus.PENDING, EvalTaskStatus.GENERATING, EvalTaskStatus.COMPILING, EvalTaskStatus.EXECUTING
    );

    private final LlmClient llmClient;
    private final CodeExtractor codeExtractor;
    private final CodeExecutionClient executionClient;
    private final EvalTaskRepository tasks;
    private final ModelResponseRepository responses;
    private final UserAccountRepository users;
    private final TransactionTemplate transaction;
    private final ExecutorService executor;
    private final Semaphore concurrencySemaphore;
    private final String defaultModelA;
    private final String defaultModelB;
    private final ConcurrentHashMap<String, AtomicBoolean> cancellationFlags = new ConcurrentHashMap<>();

    public EvalOrchestrationService(LlmClient llmClient,
                                    CodeExtractor codeExtractor,
                                    CodeExecutionClient executionClient,
                                    EvalTaskRepository tasks,
                                    ModelResponseRepository responses,
                                    UserAccountRepository users,
                                    PlatformTransactionManager transactionManager,
                                    @Qualifier("evalTaskExecutor") ExecutorService executor,
                                    @Qualifier("evalConcurrencySemaphore") Semaphore concurrencySemaphore,
                                    AppProperties properties) {
        this.llmClient = llmClient;
        this.codeExtractor = codeExtractor;
        this.executionClient = executionClient;
        this.tasks = tasks;
        this.responses = responses;
        this.users = users;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.executor = executor;
        this.concurrencySemaphore = concurrencySemaphore;
        this.defaultModelA = properties.llm().modelA();
        this.defaultModelB = properties.llm().modelB();
    }

    /** Recovers any tasks left in-flight when the server previously stopped or crashed. */
    @EventListener(ApplicationReadyEvent.class)
    public void recoverInterruptedEvaluations() {
        Integer recovered = transaction.execute(status -> {
            var stuck = tasks.findAllByStatusIn(IN_FLIGHT_STATUSES);
            for (EvalTask task : stuck) {
                task.setStatus(EvalTaskStatus.FAILED);
                task.setFailureMessage("Evaluation was interrupted by a server restart. Use Re-run to execute it again.");
                task.setCompletedAt(Instant.now());
                tasks.save(task);
            }
            return stuck.size();
        });
        if (recovered != null && recovered > 0) {
            log.warn("Recovered {} interrupted evaluation(s) to FAILED state on startup.", recovered);
        }
    }

    /** Persists a new PENDING evaluation task and dispatches it asynchronously. */
    public EvalTaskResponse submitAsync(CreateEvalRequest request, UserPrincipal ownerPrincipal) {
        EvalTask created = createPendingTask(request, ownerPrincipal.getId());
        dispatchAsync(created.getId(), created.getAttemptCount());
        return EvalTaskResponse.from(created, null);
    }

    /** Runs an evaluation synchronously (used by unit tests and internal seeding). */
    public EvalTask evaluateNow(CreateEvalRequest request, Long ownerId) {
        EvalTask created = createPendingTask(request, ownerId);
        return executeTask(created.getId(), created.getAttemptCount());
    }

    public EvalTaskResponse cancel(long taskId, UserPrincipal principal) {
        // Authorize, validate state, and commit CANCELLED BEFORE signaling any in-flight flag.
        record CancelledResult(EvalTaskResponse response, int attempt) {}
        CancelledResult result = transaction.execute(status -> {
            EvalTask task = tasks.findByIdForReview(taskId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Evaluation task " + taskId + " was not found."));
            ensureOwnerOrAdmin(task, principal);
            if (!task.getStatus().isActive()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Only pending or running evaluations can be cancelled.");
            }
            task.setStatus(EvalTaskStatus.CANCELLED);
            task.setFailureMessage("Cancelled by user.");
            task.setCompletedAt(Instant.now());
            EvalTask saved = tasks.save(task);
            saved.getTestCases().size();
            saved.getModelResponses().forEach(r -> r.getTestResults().size());
            return new CancelledResult(EvalTaskResponse.from(saved, null), saved.getAttemptCount());
        });
        var flag = cancellationFlags.get(attemptKey(taskId, result.attempt()));
        if (flag != null) {
            flag.set(true);
        }
        return result.response();
    }

    public EvalTaskResponse retry(long taskId, UserPrincipal principal) {
        EvalTask updated = transaction.execute(status -> {
            EvalTask task = tasks.findByIdForReview(taskId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Evaluation task " + taskId + " was not found."));
            ensureOwnerOrAdmin(task, principal);
            if (task.getStatus() != EvalTaskStatus.FAILED && task.getStatus() != EvalTaskStatus.CANCELLED) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Only failed or cancelled evaluations can be re-run.");
            }
            task.clearModelResponses();
            task.setStatus(EvalTaskStatus.PENDING);
            task.setFailureMessage(null);
            task.setAttemptCount(task.getAttemptCount() + 1);
            task.setStartedAt(null);
            task.setCompletedAt(null);
            EvalTask saved = tasks.save(task);
            saved.getTestCases().size();
            return saved;
        });
        dispatchAsync(updated.getId(), updated.getAttemptCount());
        return EvalTaskResponse.from(updated, null);
    }

    private void dispatchAsync(Long taskId, int attempt) {
        String key = attemptKey(taskId, attempt);
        cancellationFlags.put(key, new AtomicBoolean(false));
        executor.submit(() -> {
            boolean acquired = false;
            try {
                concurrencySemaphore.acquire();
                acquired = true;
                executeTask(taskId, attempt);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                markFailed(taskId, attempt, "Evaluation worker was interrupted.");
            } finally {
                if (acquired) {
                    concurrencySemaphore.release();
                }
                cancellationFlags.remove(key);
            }
        });
    }

    private EvalTask createPendingTask(CreateEvalRequest request, Long ownerId) {
        if (request.prompt() == null || request.prompt().isBlank()) {
            throw new IllegalArgumentException("A coding prompt is required.");
        }
        if (!JavaClassNameValidator.isValid(request.className())) {
            throw new IllegalArgumentException("A simple ASCII Java class name is required.");
        }
        String modelA = blankToDefault(request.modelA(), defaultModelA);
        String modelB = blankToDefault(request.modelB(), defaultModelB);
        double tempA = request.temperatureA() == null ? 0.2 : request.temperatureA();
        double tempB = request.temperatureB() == null ? 0.8 : request.temperatureB();
        List<TestCaseDto.TestCaseInput> inputs = request.testCases() == null ? List.of() : request.testCases();

        return transaction.execute(status -> {
            var owner = users.findById(ownerId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found."));
            var task = new EvalTask();
            task.setOwner(owner);
            task.setPrompt(request.prompt().trim());
            task.setClassName(request.className().trim());
            task.setStatus(EvalTaskStatus.PENDING);
            task.setExecutionMode(llmClient.executionMode());
            task.setProblemId(request.problemId() == null || request.problemId().isBlank() ? null : request.problemId().trim());
            task.setModelA(modelA);
            task.setModelB(modelB);
            task.setTemperatureA(tempA);
            task.setTemperatureB(tempB);
            for (int i = 0; i < inputs.size(); i++) {
                var in = inputs.get(i);
                var tc = new EvalTestCase();
                tc.setOrdinalIndex(i);
                tc.setName(in.name() == null || in.name().isBlank() ? "Test #" + (i + 1) : in.name().trim());
                tc.setStdin(in.stdin() == null ? "" : in.stdin());
                tc.setExpectedOutput(in.expectedOutput() == null ? "" : in.expectedOutput());
                task.addTestCase(tc);
            }
            return tasks.save(task);
        });
    }

    EvalTask executeTask(Long taskId, int attempt) {
        AtomicBoolean cancelled = cancellationFlags.computeIfAbsent(attemptKey(taskId, attempt), ignored -> new AtomicBoolean(false));
        if (cancelled.get()) {
            return markCancelledIfCurrent(taskId, attempt);
        }

        TaskSnapshot snapshot = transaction.execute(status -> {
            var opt = tasks.findWithDetailsById(taskId);
            if (opt.isEmpty()) {
                return null;
            }
            EvalTask task = opt.get();
            if (task.getAttemptCount() != attempt || task.getStatus() == EvalTaskStatus.CANCELLED) {
                return null;
            }
            task.setStatus(EvalTaskStatus.GENERATING);
            task.setStartedAt(Instant.now());
            tasks.save(task);
            var tcInputs = task.getTestCases().stream()
                    .map(tc -> new TestCaseDto.TestCaseInput(tc.getName(), tc.getStdin(), tc.getExpectedOutput()))
                    .toList();
            return new TaskSnapshot(task.getId(), task.getPrompt(), task.getClassName(),
                    task.getProblemId(), task.getModelA(), task.getModelB(),
                    task.getTemperatureA(), task.getTemperatureB(), tcInputs);
        });

        if (snapshot == null) {
            return tasks.findWithDetailsById(taskId).orElse(null);
        }

        CompletableFuture<GenerationResult> genFutureA = null;
        CompletableFuture<GenerationResult> genFutureB = null;
        CompletableFuture<com.evalengine.dto.ExecutionResult> execFutureA = null;
        CompletableFuture<com.evalengine.dto.ExecutionResult> execFutureB = null;
        try {
            genFutureA = CompletableFuture.supplyAsync(() ->
                    llmClient.generateCode(snapshot.prompt(), snapshot.className(), snapshot.modelA(),
                            snapshot.temperatureA(), snapshot.problemId(), "A"), executor);
            genFutureB = CompletableFuture.supplyAsync(() ->
                    llmClient.generateCode(snapshot.prompt(), snapshot.className(), snapshot.modelB(),
                            snapshot.temperatureB(), snapshot.problemId(), "B"), executor);

            GenerationResult genA = genFutureA.join();
            GenerationResult genB = genFutureB.join();

            if (cancelled.get()) {
                return markCancelledIfCurrent(taskId, attempt);
            }

            updateStatus(taskId, attempt, EvalTaskStatus.COMPILING);
            String codeA = codeExtractor.extract(genA.rawText());
            String codeB = codeExtractor.extract(genB.rawText());

            updateStatus(taskId, attempt, EvalTaskStatus.EXECUTING);
            execFutureA = CompletableFuture.supplyAsync(
                    () -> executionClient.execute(codeA, snapshot.className(), snapshot.testCases()), executor);
            execFutureB = CompletableFuture.supplyAsync(
                    () -> executionClient.execute(codeB, snapshot.className(), snapshot.testCases()), executor);

            var execA = execFutureA.join();
            var execB = execFutureB.join();

            if (cancelled.get()) {
                return markCancelledIfCurrent(taskId, attempt);
            }

            ModelResponse respA = buildModelResponse("A", snapshot.temperatureA(), genA, codeA, execA);
            ModelResponse respB = buildModelResponse("B", snapshot.temperatureB(), genB, codeB, execB);

            return transaction.execute(status -> {
                var opt = tasks.findWithDetailsById(taskId);
                if (opt.isEmpty()) {
                    return null;
                }
                EvalTask task = opt.get();
                if (task.getAttemptCount() != attempt || task.getStatus() == EvalTaskStatus.CANCELLED) {
                    return task;
                }
                task.clearModelResponses();
                task.addModelResponse(respA);
                task.addModelResponse(respB);
                responses.saveAll(List.of(respA, respB));
                task.setStatus(EvalTaskStatus.EVALUATED);
                task.setFailureMessage(null);
                task.setCompletedAt(Instant.now());
                return tasks.save(task);
            });
        } catch (CompletionException exception) {
            cancelQuietly(genFutureA, genFutureB, execFutureA, execFutureB);
            Throwable root = exception.getCause() != null ? exception.getCause() : exception;
            return markFailed(taskId, attempt, sanitizeFailureMessage(root));
        } catch (Exception exception) {
            cancelQuietly(genFutureA, genFutureB, execFutureA, execFutureB);
            return markFailed(taskId, attempt, sanitizeFailureMessage(exception));
        }
    }

    private static void cancelQuietly(CompletableFuture<?>... futures) {
        for (var f : futures) {
            if (f != null && !f.isDone()) {
                f.cancel(true);
            }
        }
    }

    private ModelResponse buildModelResponse(String label, double temperature, GenerationResult gen,
                                             String extractedCode, com.evalengine.dto.ExecutionResult exec) {
        var r = new ModelResponse();
        r.setVariantLabel(label);
        r.setModelName(gen.modelName());
        r.setTemperature(temperature);
        r.setGeneratedCode(extractedCode);
        r.setCompiled(exec.compiled());
        r.setExecutionSucceeded(exec.executionSucceeded());
        r.setPassed(exec.passed());
        r.setCorrectnessStatus(exec.correctnessStatus());
        r.setStdout(exec.stdout());
        r.setErrorMessage(exec.errorMessage());
        r.setCompilationTimeMs(exec.compilationTimeMs());
        r.setExecutionTimeMs(exec.executionTimeMs());
        r.setGenerationLatencyMs(gen.latencyMs());
        r.setPromptTokens(gen.promptTokens());
        r.setCompletionTokens(gen.completionTokens());
        r.setTotalTokens(gen.totalTokens());
        r.setPassedTestCount(exec.passedTestCount());
        r.setTotalTestCount(exec.totalTestCount());
        r.setDemoMode(gen.demoMode());
        if (exec.testResults() != null) {
            for (var tc : exec.testResults()) {
                var entity = new TestCaseResult();
                entity.setOrdinalIndex(tc.ordinalIndex());
                entity.setName(tc.name());
                entity.setStdin(tc.stdin() == null ? "" : tc.stdin());
                entity.setExpectedOutput(tc.expectedOutput() == null ? "" : tc.expectedOutput());
                entity.setActualOutput(tc.actualOutput() == null ? "" : tc.actualOutput());
                entity.setPassed(tc.passed());
                entity.setStatus(tc.status());
                entity.setErrorMessage(tc.errorMessage());
                entity.setExecutionTimeMs(tc.executionTimeMs());
                r.addTestResult(entity);
            }
        }
        return r;
    }

    private void updateStatus(Long taskId, int attempt, EvalTaskStatus nextStatus) {
        transaction.executeWithoutResult(status -> tasks.findById(taskId).ifPresent(task -> {
            if (task.getAttemptCount() == attempt && task.getStatus() != EvalTaskStatus.CANCELLED) {
                task.setStatus(nextStatus);
                tasks.save(task);
            }
        }));
    }

    private EvalTask markFailed(Long taskId, int attempt, String message) {
        log.warn("Evaluation task {} (attempt {}) failed: {}", taskId, attempt, message);
        return transaction.execute(status -> {
            var opt = tasks.findWithDetailsById(taskId);
            if (opt.isEmpty()) {
                return null;
            }
            EvalTask task = opt.get();
            if (task.getAttemptCount() != attempt || task.getStatus() == EvalTaskStatus.CANCELLED) {
                return task;
            }
            task.setStatus(EvalTaskStatus.FAILED);
            task.setFailureMessage(message);
            task.setCompletedAt(Instant.now());
            return tasks.save(task);
        });
    }

    private EvalTask markCancelledIfCurrent(Long taskId, int attempt) {
        return transaction.execute(status -> {
            var opt = tasks.findWithDetailsById(taskId);
            if (opt.isEmpty()) {
                return null;
            }
            EvalTask task = opt.get();
            if (task.getAttemptCount() != attempt) {
                return task;
            }
            task.setStatus(EvalTaskStatus.CANCELLED);
            task.setFailureMessage("Cancelled by user.");
            task.setCompletedAt(Instant.now());
            return tasks.save(task);
        });
    }

    private static void ensureOwnerOrAdmin(EvalTask task, UserPrincipal principal) {
        if (principal.isAdmin()) {
            return;
        }
        if (task.getOwner() == null || !task.getOwner().getId().equals(principal.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the owner or an admin can modify this evaluation.");
        }
    }

    private static String attemptKey(Long taskId, int attempt) {
        return taskId + ":" + attempt;
    }

    private static String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static String sanitizeFailureMessage(Throwable error) {
        String msg = error.getMessage();
        if (msg == null || msg.isBlank()) {
            return error.getClass().getSimpleName();
        }
        return msg.length() > 1000 ? msg.substring(0, 1000) : msg;
    }

    private record TaskSnapshot(
            Long id,
            String prompt,
            String className,
            String problemId,
            String modelA,
            String modelB,
            double temperatureA,
            double temperatureB,
            List<TestCaseDto.TestCaseInput> testCases
    ) {
    }
}
