package com.evalengine.service.eval;

import com.evalengine.config.AppProperties;
import com.evalengine.dto.CreateEvalRequest;
import com.evalengine.dto.EvalTaskResponse;
import com.evalengine.dto.ExecutionResult;
import com.evalengine.dto.TestCaseDto;
import com.evalengine.model.CandidateAttempt;
import com.evalengine.model.CorrectnessStatus;
import com.evalengine.model.EvalTask;
import com.evalengine.model.EvalTaskStatus;
import com.evalengine.model.EvalTestCase;
import com.evalengine.model.ExecutionMode;
import com.evalengine.model.ModelResponse;
import com.evalengine.model.TestCaseResult;
import com.evalengine.repository.CandidateAttemptRepository;
import com.evalengine.repository.EvalTaskRepository;
import com.evalengine.repository.ModelResponseRepository;
import com.evalengine.repository.UserAccountRepository;
import com.evalengine.security.UserPrincipal;
import com.evalengine.service.llm.GenerationResult;
import com.evalengine.service.llm.LlmClient;
import com.evalengine.service.llm.OpenAiCompatibleLlmClient;
import com.evalengine.service.llm.ProviderRegistryService;
import com.evalengine.service.sandbox.CodeExecutionClient;
import com.evalengine.service.sandbox.CodeExtractor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Coordinates the asynchronous evaluation lifecycle without holding database transactions
 * open during external LLM calls or isolated code execution.
 *
 * <p>Key guarantees:
 * <ul>
 *   <li>Bounded concurrency (sequential by default in local Ollama mode).</li>
 *   <li>Per-candidate persistence: if A succeeds and B fails/times out, A is saved immediately and the task enters {@code PARTIAL}.</li>
 *   <li>Single-variant retry without regenerating an already succeeded sibling.</li>
 *   <li>Immutable attempt history in {@code candidate_attempts}.</li>
 *   <li>Extraction failures are persisted as {@code EXTRACTION_FAILED}, distinct from {@code COMPILATION_ERROR}.</li>
 *   <li>Duplicate normalized code is detected and disclosed without altering model outputs.</li>
 *   <li>Cancellation and stale-attempt guards scoped by {@code (taskId, attemptCount)}.</li>
 * </ul>
 */
@Service
public class EvalOrchestrationService {

    private static final Logger log = LoggerFactory.getLogger(EvalOrchestrationService.class);
    private static final int MAX_ACTIVE_TASKS_PER_USER = 5;
    private static final int MAX_REPAIR_ATTEMPTS = 2;
    private static final Set<EvalTaskStatus> IN_FLIGHT_STATUSES = Set.of(
            EvalTaskStatus.PENDING, EvalTaskStatus.GENERATING, EvalTaskStatus.COMPILING, EvalTaskStatus.EXECUTING
    );
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final LlmClient llmClient;
    private final CodeExtractor codeExtractor;
    private final CodeExecutionClient executionClient;
    private final EvalTaskRepository tasks;
    private final ModelResponseRepository responses;
    private final CandidateAttemptRepository attempts;
    private final UserAccountRepository users;
    private final ProviderRegistryService providerRegistry;
    private final TransactionTemplate transaction;
    private final ExecutorService executor;
    private final Semaphore concurrencySemaphore;
    private final String defaultModelA;
    private final String defaultModelB;
    private final int llmMaxConcurrency;
    private final String defaultComparisonMode;
    private final ConcurrentHashMap<String, AtomicBoolean> cancellationFlags = new ConcurrentHashMap<>();

    @Autowired
    public EvalOrchestrationService(LlmClient llmClient,
                                    CodeExtractor codeExtractor,
                                    CodeExecutionClient executionClient,
                                    EvalTaskRepository tasks,
                                    ModelResponseRepository responses,
                                    CandidateAttemptRepository attempts,
                                    UserAccountRepository users,
                                    ProviderRegistryService providerRegistry,
                                    PlatformTransactionManager transactionManager,
                                    @Qualifier("evalTaskExecutor") ExecutorService executor,
                                    @Qualifier("evalConcurrencySemaphore") Semaphore concurrencySemaphore,
                                    AppProperties properties) {
        this.llmClient = llmClient;
        this.codeExtractor = codeExtractor;
        this.executionClient = executionClient;
        this.tasks = tasks;
        this.responses = responses;
        this.attempts = attempts;
        this.users = users;
        this.providerRegistry = providerRegistry;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.executor = executor;
        this.concurrencySemaphore = concurrencySemaphore;
        this.defaultModelA = properties.llm().modelA();
        this.defaultModelB = properties.llm().modelB();
        this.llmMaxConcurrency = Math.max(1, properties.llm().maxConcurrency());
        this.defaultComparisonMode = properties.llm().comparisonMode();
    }

    /** Recovers any tasks left in-flight when the server previously stopped or crashed. */
    @EventListener(ApplicationReadyEvent.class)
    public void recoverInterruptedEvaluations() {
        Integer recovered = transaction.execute(status -> {
            var stuck = tasks.findAllByStatusIn(IN_FLIGHT_STATUSES);
            for (EvalTask task : stuck) {
                task.setStatus(task.getModelResponses().size() == 1 ? EvalTaskStatus.PARTIAL : EvalTaskStatus.FAILED);
                task.setFailureMessage("Evaluation was interrupted by a server restart. Use Re-run to continue.");
                task.setCompletedAt(Instant.now());
                tasks.save(task);
            }
            return stuck.size();
        });
        if (recovered != null && recovered > 0) {
            log.warn("Recovered {} interrupted evaluation(s) on startup.", recovered);
        }
    }

    /** Persists a new PENDING evaluation task and dispatches it asynchronously. */
    public EvalTaskResponse submitAsync(CreateEvalRequest request, UserPrincipal ownerPrincipal) {
        long activeForUser = tasks.countByOwnerIdAndStatusIn(ownerPrincipal.getId(), IN_FLIGHT_STATUSES);
        if (activeForUser >= MAX_ACTIVE_TASKS_PER_USER) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Active evaluation limit reached (" + MAX_ACTIVE_TASKS_PER_USER + " queued/running). Wait for one to finish.");
        }
        EvalTask created = createPendingTask(request, ownerPrincipal.getId());
        dispatchAsync(created.getId(), created.getAttemptCount(), null);
        return EvalTaskResponse.from(created, null);
    }

    /** Runs an evaluation synchronously (used by unit tests and DEMO seeding). */
    public EvalTask evaluateNow(CreateEvalRequest request, Long ownerId) {
        EvalTask created = createPendingTask(request, ownerId);
        return executeTask(created.getId(), created.getAttemptCount(), null);
    }

    public EvalTaskResponse cancel(long taskId, UserPrincipal principal) {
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
        return retry(taskId, null, principal);
    }

    /**
     * Retries either both variants (when {@code onlyVariant} is null) or ONLY the specified variant
     * ("A" or "B") without regenerating the sibling that already succeeded.
     */
    public EvalTaskResponse retry(long taskId, String onlyVariant, UserPrincipal principal) {
        String normalizedVariant = onlyVariant == null || onlyVariant.isBlank()
                ? null : onlyVariant.trim().toUpperCase(Locale.ROOT);
        if (normalizedVariant != null && !normalizedVariant.equals("A") && !normalizedVariant.equals("B")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "variant must be A or B.");
        }

        EvalTask updated = transaction.execute(status -> {
            EvalTask task = tasks.findByIdForReview(taskId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Evaluation task " + taskId + " was not found."));
            ensureOwnerOrAdmin(task, principal);
            if (task.getStatus() != EvalTaskStatus.FAILED
                    && task.getStatus() != EvalTaskStatus.CANCELLED
                    && task.getStatus() != EvalTaskStatus.PARTIAL) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Only failed, partial, or cancelled evaluations can be re-run.");
            }
            if (normalizedVariant == null) {
                task.clearModelResponses();
                task.setDuplicateDetected(false);
            } else {
                // Remove only the variant being retried — preserve sibling intact.
                var toRemove = task.getModelResponses().stream()
                        .filter(r -> normalizedVariant.equals(r.getVariantLabel()))
                        .toList();
                responses.deleteAll(toRemove);
            }
            task.setStatus(EvalTaskStatus.PENDING);
            task.setFailureMessage(null);
            task.setAttemptCount(task.getAttemptCount() + 1);
            task.setStartedAt(null);
            task.setCompletedAt(null);
            EvalTask saved = tasks.save(task);
            saved.getTestCases().size();
            saved.getModelResponses().forEach(r -> r.getTestResults().size());
            return saved;
        });
        dispatchAsync(updated.getId(), updated.getAttemptCount(), normalizedVariant);
        return EvalTaskResponse.from(updated, null);
    }

    /** Runs one opt-in controlled repair attempt for a failed candidate using visible diagnostics only. */
    public CandidateAttempt repairCandidate(long taskId, String variantLabel, UserPrincipal principal) {
        String variant = variantLabel == null ? "" : variantLabel.trim().toUpperCase(Locale.ROOT);
        if (!variant.equals("A") && !variant.equals("B")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "variant must be A or B.");
        }
        if (!(llmClient instanceof OpenAiCompatibleLlmClient openAiClient)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Automated repair requires local Ollama or a configured live LLM provider.");
        }

        record RepairSnapshot(EvalTask task, ModelResponse prev, List<TestCaseDto.TestCaseInput> visible,
                              List<TestCaseDto.TestCaseInput> holdout, int nextRepairNumber) {}
        RepairSnapshot snap = transaction.execute(status -> {
            EvalTask task = tasks.findWithDetailsById(taskId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Evaluation task " + taskId + " was not found."));
            ensureOwnerOrAdmin(task, principal);
            ModelResponse prev = task.getModelResponses().stream()
                    .filter(r -> variant.equals(r.getVariantLabel()))
                    .findFirst()
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Variant " + variant + " not found."));
            if (prev.getCorrectnessStatus() == CorrectnessStatus.EXECUTION_UNAVAILABLE) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot repair an infrastructure/worker outage.");
            }
            if (prev.isPassed()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Variant " + variant + " already passed all verified tests.");
            }
            int nextRepair = prev.getRepairAttempt() + 1;
            if (nextRepair > MAX_REPAIR_ATTEMPTS) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Maximum repair attempts (" + MAX_REPAIR_ATTEMPTS + ") reached for variant " + variant + ".");
            }
            var visible = task.getTestCases().stream()
                    .filter(tc -> !"HOLDOUT".equalsIgnoreCase(tc.getVisibility()))
                    .map(tc -> new TestCaseDto.TestCaseInput(tc.getName(), tc.getStdin(), tc.getExpectedOutput(),
                            tc.getCategory(), tc.getVisibility(), tc.getSource(), tc.isVerified(),
                            tc.getComparisonMode(), tc.getNumericTolerance()))
                    .toList();
            var holdout = task.getTestCases().stream()
                    .filter(tc -> "HOLDOUT".equalsIgnoreCase(tc.getVisibility()))
                    .map(tc -> new TestCaseDto.TestCaseInput(tc.getName(), tc.getStdin(), tc.getExpectedOutput(),
                            tc.getCategory(), tc.getVisibility(), tc.getSource(), tc.isVerified(),
                            tc.getComparisonMode(), tc.getNumericTolerance()))
                    .toList();
            return new RepairSnapshot(task, prev, visible, holdout, nextRepair);
        });

        // Visible diagnostics only — NEVER send hidden or holdout test inputs/answers to the repair prompt.
        String visibleError = snap.prev().getErrorMessage() == null ? "" : snap.prev().getErrorMessage();
        String systemPrompt = """
                Repair the Java 21 program below to fix the reported error.
                Return ONLY complete standalone Java 21 source with `public class %s` and no package declaration.
                Use only the standard library.
                """.formatted(snap.task().getClassName());
        String userPrompt = """
                Original problem:
                %s

                Previous source:
                ```java
                %s
                ```

                Visible diagnostic summary:
                Status: %s
                %s
                """.formatted(
                snap.task().getPrompt(),
                snap.prev().getGeneratedCode(),
                snap.prev().getCorrectnessStatus(),
                visibleError.length() > 1500 ? visibleError.substring(0, 1500) : visibleError
        );

        var outcome = openAiClient.completeText(systemPrompt, userPrompt, snap.prev().getModelName(), 0.1, 1536);
        var extraction = codeExtractor.extractChecked(outcome.content(), snap.task().getLanguage());
        boolean sameAsBefore = DuplicateDetector.areDuplicates(snap.prev().getGeneratedCode(), extraction.code());

        ExecutionResult exec = extraction.success()
                ? executionClient.execute(extraction.code(), snap.task().getClassName(), snap.visible())
                : extractionFailureResult(extraction.failureReason(), snap.visible().size());
        ExecutionResult holdoutExec = (extraction.success() && !snap.holdout().isEmpty())
                ? executionClient.execute(extraction.code(), snap.task().getClassName(), snap.holdout())
                : null;

        return transaction.execute(status -> {
            EvalTask task = tasks.findWithDetailsById(taskId).orElseThrow();
            CandidateAttempt attemptRow = new CandidateAttempt();
            attemptRow.setEvalTask(task);
            attemptRow.setVariantLabel(variant);
            attemptRow.setAttemptNumber(task.getAttemptCount());
            attemptRow.setRepairAttempt(snap.nextRepairNumber());
            attemptRow.setRepair(true);
            attemptRow.setProviderId(providerRegistry.activeProviderId());
            attemptRow.setModelName(snap.prev().getModelName());
            attemptRow.setReturnedModel(outcome.returnedModel());
            attemptRow.setStrategyLabel("repair-v1");
            attemptRow.setPromptTemplateVersion("repair-v1");
            attemptRow.setRequestId(outcome.requestId());
            attemptRow.setFinishReason(outcome.finishReason());
            attemptRow.setRawResponse(outcome.content());
            attemptRow.setExtractedCode(extraction.code());
            attemptRow.setSourceDiff(sameAsBefore ? "(no change from previous candidate)" : "modified");
            attemptRow.setCandidateStatus(extraction.success() ? "COMPLETED" : "EXTRACTION_FAILED");
            attemptRow.setCorrectnessStatus(exec.correctnessStatus());
            attemptRow.setErrorMessage(sameAsBefore ? "Repair produced identical source code; stopped." : exec.errorMessage());
            attemptRow.setGenerationLatencyMs(outcome.latencyMs());
            attemptRow.setCompilationTimeMs(exec.compilationTimeMs());
            attemptRow.setExecutionTimeMs(exec.executionTimeMs());
            attemptRow.setPromptTokens(outcome.promptTokens());
            attemptRow.setCompletionTokens(outcome.completionTokens());
            attemptRow.setTotalTokens(outcome.totalTokens());
            attemptRow.setPassedTestCount(exec.passedTestCount());
            attemptRow.setTotalTestCount(exec.totalTestCount());
            if (holdoutExec != null) {
                attemptRow.setHoldoutPassedCount(holdoutExec.passedTestCount());
                attemptRow.setHoldoutTotalCount(holdoutExec.totalTestCount());
            }
            return attempts.save(attemptRow);
        });
    }

    private void dispatchAsync(Long taskId, int attempt, String onlyVariant) {
        String key = attemptKey(taskId, attempt);
        cancellationFlags.put(key, new AtomicBoolean(false));
        executor.submit(() -> {
            boolean acquired = false;
            try {
                concurrencySemaphore.acquire();
                acquired = true;
                executeTask(taskId, attempt, onlyVariant);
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
        if (!providerRegistry.isModelAllowed(modelA)) {
            throw new IllegalArgumentException("Model A '" + modelA + "' is not in the server-configured allowlist.");
        }
        if (!providerRegistry.isModelAllowed(modelB)) {
            throw new IllegalArgumentException("Model B '" + modelB + "' is not in the server-configured allowlist.");
        }

        ExecutionMode mode = llmClient.executionMode();
        String requestedComp = request.comparisonMode() == null || request.comparisonMode().isBlank()
                ? defaultComparisonMode : request.comparisonMode().trim().toLowerCase(Locale.ROOT);
        String comparisonMode = mode == ExecutionMode.DEMO
                ? "demo"
                : ("model".equals(requestedComp) && !modelA.equals(modelB) ? "model" : "strategy");
        boolean excludeFromCrossModelWinRate = "strategy".equals(comparisonMode) && modelA.equals(modelB);

        double tempA = request.temperatureA() == null ? 0.2 : request.temperatureA();
        double tempB = request.temperatureB() == null
                ? ("strategy".equals(comparisonMode) ? tempA : 0.8)
                : request.temperatureB();
        String language = request.language() == null || request.language().isBlank()
                ? "java" : request.language().trim().toLowerCase(Locale.ROOT);
        if (!Set.of("java", "python", "cpp", "javascript", "go").contains(language)) {
            throw new IllegalArgumentException("Unsupported language: " + language);
        }
        String providerId = providerRegistry.activeProviderId();
        boolean blind = Boolean.TRUE.equals(request.blindReviewEnabled());
        boolean swapped = blind && SECURE_RANDOM.nextBoolean();

        List<TestCaseDto.TestCaseInput> inputs = request.testCases() == null ? List.of() : request.testCases();

        return transaction.execute(status -> {
            var owner = users.findById(ownerId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found."));
            var task = new EvalTask();
            task.setOwner(owner);
            task.setPrompt(request.prompt().trim());
            task.setClassName(request.className().trim());
            task.setStatus(EvalTaskStatus.PENDING);
            task.setExecutionMode(mode);
            task.setProblemId(request.problemId() == null || request.problemId().isBlank() ? null : request.problemId().trim());
            task.setModelA(modelA);
            task.setModelB(modelB);
            task.setTemperatureA(tempA);
            task.setTemperatureB(tempB);
            task.setLanguage(language);
            task.setComparisonMode(comparisonMode);
            task.setProviderA(providerId);
            task.setProviderB(providerId);
            task.setBlindReviewEnabled(blind);
            task.setBlindOrderSwapped(swapped);
            task.setStrategyComparisonExcluded(excludeFromCrossModelWinRate);
            task.setAiReviewEnabled(Boolean.TRUE.equals(request.aiReviewEnabled()));
            task.setRepairEnabled(Boolean.TRUE.equals(request.repairEnabled()));
            task.setProblemFamily(request.problemFamily());
            for (int i = 0; i < inputs.size(); i++) {
                var in = inputs.get(i);
                var tc = new EvalTestCase();
                tc.setOrdinalIndex(i);
                tc.setName(in.name() == null || in.name().isBlank() ? "Test #" + (i + 1) : in.name().trim());
                tc.setStdin(in.stdin() == null ? "" : in.stdin());
                tc.setExpectedOutput(in.expectedOutput() == null ? "" : in.expectedOutput());
                tc.setCategory(blankToDefault(in.category(), "standard"));
                tc.setVisibility(normalizeVisibility(in.visibility()));
                tc.setSource(normalizeSource(in.source()));
                tc.setVerified(in.verified() == null || in.verified());
                tc.setComparisonMode(normalizeComparison(in.comparisonMode()));
                tc.setNumericTolerance(in.numericTolerance());
                task.addTestCase(tc);
            }
            return tasks.save(task);
        });
    }

    EvalTask executeTask(Long taskId, int attempt, String onlyVariant) {
        AtomicBoolean cancelled = cancellationFlags.computeIfAbsent(attemptKey(taskId, attempt), ignored -> new AtomicBoolean(false));
        if (cancelled.get()) {
            return markCancelledIfCurrent(taskId, attempt);
        }

        TaskSnapshot snapshot = transaction.execute(status -> {
            var opt = tasks.findWithDetailsById(taskId);
            if (opt.isEmpty()) return null;
            EvalTask task = opt.get();
            if (task.getAttemptCount() != attempt || task.getStatus() == EvalTaskStatus.CANCELLED) return null;
            task.setStatus(EvalTaskStatus.GENERATING);
            task.setStartedAt(Instant.now());
            tasks.save(task);
            var evalTests = task.getTestCases().stream()
                    .filter(tc -> !"HOLDOUT".equalsIgnoreCase(tc.getVisibility()))
                    .map(tc -> new TestCaseDto.TestCaseInput(
                            tc.getName(), tc.getStdin(), tc.getExpectedOutput(),
                            tc.getCategory(), tc.getVisibility(), tc.getSource(),
                            tc.isVerified(), tc.getComparisonMode(), tc.getNumericTolerance()))
                    .toList();
            return new TaskSnapshot(task.getId(), task.getPrompt(), task.getClassName(),
                    task.getProblemId(), task.getModelA(), task.getModelB(),
                    task.getTemperatureA(), task.getTemperatureB(), task.getLanguage(),
                    task.getComparisonMode(), evalTests);
        });

        if (snapshot == null) {
            return tasks.findWithDetailsById(taskId).orElse(null);
        }

        boolean runA = onlyVariant == null || "A".equals(onlyVariant);
        boolean runB = onlyVariant == null || "B".equals(onlyVariant);

        CandidateOutcome outcomeA = null;
        CandidateOutcome outcomeB = null;

        try {
            if (llmMaxConcurrency <= 1 || !(runA && runB)) {
                // Sequential execution on single-GPU/CPU laptop (default for local Ollama) — saves A immediately!
                if (runA) {
                    outcomeA = runSingleCandidate(snapshot, "A", snapshot.modelA(), snapshot.temperatureA(), cancelled, attempt);
                    if (outcomeA != null) {
                        persistSingleCandidate(taskId, attempt, outcomeA);
                    }
                }
                if (cancelled.get()) return markCancelledIfCurrent(taskId, attempt);
                if (runB) {
                    outcomeB = runSingleCandidate(snapshot, "B", snapshot.modelB(), snapshot.temperatureB(), cancelled, attempt);
                    if (outcomeB != null) {
                        persistSingleCandidate(taskId, attempt, outcomeB);
                    }
                }
            } else {
                // Concurrent execution when provider concurrency >= 2 (e.g., remote cloud providers)
                var futA = CompletableFuture.supplyAsync(() ->
                        runSingleCandidate(snapshot, "A", snapshot.modelA(), snapshot.temperatureA(), cancelled, attempt), executor);
                var futB = CompletableFuture.supplyAsync(() ->
                        runSingleCandidate(snapshot, "B", snapshot.modelB(), snapshot.temperatureB(), cancelled, attempt), executor);
                outcomeA = futA.join();
                outcomeB = futB.join();
                if (outcomeA != null) persistSingleCandidate(taskId, attempt, outcomeA);
                if (outcomeB != null) persistSingleCandidate(taskId, attempt, outcomeB);
            }

            if (cancelled.get()) {
                return markCancelledIfCurrent(taskId, attempt);
            }

            return finalizeTaskState(taskId, attempt);
        } catch (CompletionException ex) {
            Throwable root = ex.getCause() != null ? ex.getCause() : ex;
            return markFailed(taskId, attempt, sanitizeFailureMessage(root));
        } catch (Exception ex) {
            return markFailed(taskId, attempt, sanitizeFailureMessage(ex));
        }
    }

    private CandidateOutcome runSingleCandidate(TaskSnapshot snapshot, String label, String modelName,
                                                double temp, AtomicBoolean cancelled, int attemptNumber) {
        if (cancelled.get()) {
            return null;
        }
        GenerationResult gen;
        try {
            if (llmClient instanceof OpenAiCompatibleLlmClient openAiClient) {
                gen = openAiClient.generateCode(snapshot.prompt(), snapshot.className(), modelName,
                        temp, snapshot.problemId(), label, snapshot.comparisonMode());
            } else {
                gen = llmClient.generateCode(snapshot.prompt(), snapshot.className(), modelName,
                        temp, snapshot.problemId(), label);
            }
        } catch (Exception ex) {
            String msg = sanitizeFailureMessage(ex);
            log.warn("Candidate {} generation failed for task {}: {}", label, snapshot.id(), msg);
            return CandidateOutcome.failed(label, providerRegistry.activeProviderId(), modelName, temp, attemptNumber, msg);
        }

        if (cancelled.get()) {
            return null;
        }

        updateStatus(snapshot.id(), attemptNumber, EvalTaskStatus.COMPILING);
        var extraction = codeExtractor.extractChecked(gen.rawText(), snapshot.language());
        if (!extraction.success()) {
            ExecutionResult extFail = extractionFailureResult(extraction.failureReason(), snapshot.testCases().size());
            return CandidateOutcome.completed(label, providerRegistry.activeProviderId(), temp, attemptNumber,
                    gen, extraction.code(), "EXTRACTION_FAILED", extFail);
        }

        updateStatus(snapshot.id(), attemptNumber, EvalTaskStatus.EXECUTING);
        ExecutionResult exec = executionClient.execute(extraction.code(), snapshot.className(), snapshot.testCases());
        return CandidateOutcome.completed(label, providerRegistry.activeProviderId(), temp, attemptNumber,
                gen, extraction.code(), "COMPLETED", exec);
    }

    private void persistSingleCandidate(Long taskId, int attempt, CandidateOutcome outcome) {
        transaction.executeWithoutResult(status -> {
            var opt = tasks.findWithDetailsById(taskId);
            if (opt.isEmpty()) return;
            EvalTask task = opt.get();
            if (task.getAttemptCount() != attempt || task.getStatus() == EvalTaskStatus.CANCELLED) return;

            // Save immutable attempt row
            CandidateAttempt attemptRow = new CandidateAttempt();
            attemptRow.setEvalTask(task);
            attemptRow.setVariantLabel(outcome.variantLabel());
            attemptRow.setAttemptNumber(attempt);
            attemptRow.setRepairAttempt(0);
            attemptRow.setRepair(false);
            attemptRow.setProviderId(outcome.providerId());
            attemptRow.setModelName(outcome.modelName());
            attemptRow.setReturnedModel(outcome.returnedModel());
            attemptRow.setStrategyLabel(outcome.strategyLabel());
            attemptRow.setPromptTemplateVersion(outcome.promptTemplateVersion());
            attemptRow.setRequestId(outcome.requestId());
            attemptRow.setFinishReason(outcome.finishReason());
            attemptRow.setRawResponse(outcome.rawResponse());
            attemptRow.setExtractedCode(outcome.extractedCode());
            attemptRow.setCandidateStatus(outcome.candidateStatus());
            attemptRow.setCorrectnessStatus(outcome.exec().correctnessStatus());
            attemptRow.setErrorMessage(outcome.exec().errorMessage());
            attemptRow.setGenerationLatencyMs(outcome.latencyMs());
            attemptRow.setCompilationTimeMs(outcome.exec().compilationTimeMs());
            attemptRow.setExecutionTimeMs(outcome.exec().executionTimeMs());
            attemptRow.setPromptTokens(outcome.promptTokens());
            attemptRow.setCompletionTokens(outcome.completionTokens());
            attemptRow.setTotalTokens(outcome.totalTokens());
            attemptRow.setPassedTestCount(outcome.exec().passedTestCount());
            attemptRow.setTotalTestCount(outcome.exec().totalTestCount());
            attempts.save(attemptRow);

            // Replace current response row for this variant label
            var existing = task.getModelResponses().stream()
                    .filter(r -> outcome.variantLabel().equals(r.getVariantLabel()))
                    .toList();
            if (!existing.isEmpty()) {
                responses.deleteAll(existing);
                responses.flush();
            }

            if (!"FAILED".equals(outcome.candidateStatus())) {
                ModelResponse mr = buildModelResponse(outcome);
                mr.setEvalTask(task);
                responses.save(mr);
            }
        });
    }

    private EvalTask finalizeTaskState(Long taskId, int attempt) {
        return transaction.execute(status -> {
            var opt = tasks.findWithDetailsById(taskId);
            if (opt.isEmpty()) return null;
            EvalTask task = opt.get();
            if (task.getAttemptCount() != attempt || task.getStatus() == EvalTaskStatus.CANCELLED) return task;

            List<ModelResponse> current = task.getModelResponses();
            if (current.size() >= 2) {
                ModelResponse a = current.get(0);
                ModelResponse b = current.get(1);
                boolean dup = DuplicateDetector.areDuplicates(a.getGeneratedCode(), b.getGeneratedCode());
                task.setDuplicateDetected(dup);
                a.setDuplicate(dup);
                b.setDuplicate(dup);
                responses.saveAll(List.of(a, b));
                task.setStatus(EvalTaskStatus.EVALUATED);
                task.setFailureMessage(null);
            } else if (current.size() == 1) {
                String okLabel = current.getFirst().getVariantLabel();
                String missingLabel = "A".equals(okLabel) ? "B" : "A";
                task.setStatus(EvalTaskStatus.PARTIAL);
                task.setFailureMessage("Candidate " + okLabel + " completed, but Candidate " + missingLabel
                        + " failed. Use Retry " + missingLabel + " to re-run only the failed candidate.");
            } else {
                task.setStatus(EvalTaskStatus.FAILED);
                var lastErr = attempts.findAllByEvalTaskIdOrderByAttemptNumberAscRepairAttemptAscVariantLabelAsc(taskId).stream()
                        .filter(a -> a.getAttemptNumber() == attempt && a.getErrorMessage() != null && !a.getErrorMessage().isBlank())
                        .map(CandidateAttempt::getErrorMessage)
                        .reduce((first, second) -> first + " | " + second)
                        .orElse("Both candidate generations failed.");
                task.setFailureMessage(lastErr);
            }
            task.setCompletedAt(Instant.now());
            return tasks.save(task);
        });
    }

    private ModelResponse buildModelResponse(CandidateOutcome o) {
        var r = new ModelResponse();
        r.setVariantLabel(o.variantLabel());
        r.setModelName(o.modelName());
        r.setTemperature(o.temperature());
        r.setGeneratedCode(o.extractedCode());
        r.setCompiled(o.exec().compiled());
        r.setExecutionSucceeded(o.exec().executionSucceeded());
        r.setPassed(o.exec().passed());
        r.setCorrectnessStatus(o.exec().correctnessStatus());
        r.setStdout(o.exec().stdout());
        r.setErrorMessage(o.exec().errorMessage());
        r.setCompilationTimeMs(o.exec().compilationTimeMs());
        r.setExecutionTimeMs(o.exec().executionTimeMs());
        r.setGenerationLatencyMs(o.latencyMs());
        r.setPromptTokens(o.promptTokens());
        r.setCompletionTokens(o.completionTokens());
        r.setTotalTokens(o.totalTokens());
        r.setPassedTestCount(o.exec().passedTestCount());
        r.setTotalTestCount(o.exec().totalTestCount());
        r.setDemoMode(o.demoMode());
        r.setProviderId(o.providerId());
        r.setReturnedModel(o.returnedModel());
        r.setStrategyLabel(o.strategyLabel());
        r.setPromptTemplateVersion(o.promptTemplateVersion());
        r.setRequestId(o.requestId());
        r.setFinishReason(o.finishReason());
        r.setRawResponse(o.rawResponse());
        r.setNormalizedCodeHash(DuplicateDetector.sha256Normalized(o.extractedCode()));
        r.setCandidateStatus(o.candidateStatus());
        r.setExecutionState(o.exec().correctnessStatus() == CorrectnessStatus.EXECUTION_UNAVAILABLE
                ? "UNAVAILABLE"
                : o.exec().correctnessStatus() == CorrectnessStatus.EXTRACTION_FAILED
                        ? "NOT_RUN"
                        : "EXECUTED");
        r.setAttemptNumber(o.attemptNumber());
        r.setRepairAttempt(0);

        if (o.exec().testResults() != null) {
            for (var tc : o.exec().testResults()) {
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

    private static ExecutionResult extractionFailureResult(String reason, int totalTests) {
        return new ExecutionResult(false, false, false, CorrectnessStatus.EXTRACTION_FAILED,
                "", reason == null ? "Failed to extract source code from model output." : reason,
                0, 0, List.of(), 0, totalTests);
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
            if (opt.isEmpty()) return null;
            EvalTask task = opt.get();
            if (task.getAttemptCount() != attempt || task.getStatus() == EvalTaskStatus.CANCELLED) return task;
            task.setStatus(task.getModelResponses().size() == 1 ? EvalTaskStatus.PARTIAL : EvalTaskStatus.FAILED);
            task.setFailureMessage(message);
            task.setCompletedAt(Instant.now());
            return tasks.save(task);
        });
    }

    private EvalTask markCancelledIfCurrent(Long taskId, int attempt) {
        return transaction.execute(status -> {
            var opt = tasks.findWithDetailsById(taskId);
            if (opt.isEmpty()) return null;
            EvalTask task = opt.get();
            if (task.getAttemptCount() != attempt) return task;
            task.setStatus(EvalTaskStatus.CANCELLED);
            task.setFailureMessage("Cancelled by user.");
            task.setCompletedAt(Instant.now());
            return tasks.save(task);
        });
    }

    private static void ensureOwnerOrAdmin(EvalTask task, UserPrincipal principal) {
        if (principal.isAdmin()) return;
        if (task.getOwner() == null || !task.getOwner().getId().equals(principal.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the owner or an admin can modify this evaluation.");
        }
    }

    private static String normalizeVisibility(String raw) {
        if (raw == null || raw.isBlank()) return "VISIBLE";
        String up = raw.trim().toUpperCase(Locale.ROOT);
        return Set.of("VISIBLE", "HIDDEN", "HOLDOUT").contains(up) ? up : "VISIBLE";
    }

    private static String normalizeSource(String raw) {
        if (raw == null || raw.isBlank()) return "USER";
        String up = raw.trim().toUpperCase(Locale.ROOT);
        return Set.of("USER", "CATALOG", "IMPORTED", "AI_PROPOSAL").contains(up) ? up : "USER";
    }

    private static String normalizeComparison(String raw) {
        if (raw == null || raw.isBlank()) return "NORMALIZED";
        String up = raw.trim().toUpperCase(Locale.ROOT);
        return Set.of("EXACT", "NORMALIZED", "NUMERIC_TOLERANCE").contains(up) ? up : "NORMALIZED";
    }

    private static String attemptKey(Long taskId, int attempt) {
        return taskId + ":" + attempt;
    }

    private static String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static String sanitizeFailureMessage(Throwable error) {
        String msg = error.getMessage();
        if (msg == null || msg.isBlank()) return error.getClass().getSimpleName();
        return msg.length() > 1000 ? msg.substring(0, 1000) : msg;
    }

    private record TaskSnapshot(
            Long id, String prompt, String className, String problemId,
            String modelA, String modelB, double temperatureA, double temperatureB,
            String language, String comparisonMode, List<TestCaseDto.TestCaseInput> testCases
    ) {}

    private record CandidateOutcome(
            String variantLabel, String providerId, String modelName, String returnedModel,
            double temperature, int attemptNumber, String strategyLabel, String promptTemplateVersion,
            String requestId, String finishReason, String rawResponse, String extractedCode,
            String candidateStatus, long latencyMs, Integer promptTokens, Integer completionTokens,
            Integer totalTokens, boolean demoMode, ExecutionResult exec
    ) {
        static CandidateOutcome failed(String label, String providerId, String modelName,
                                       double temp, int attemptNumber, String message) {
            var exec = new ExecutionResult(false, false, false, CorrectnessStatus.EXECUTION_UNAVAILABLE,
                    "", message, 0, 0, List.of(), 0, 0);
            return new CandidateOutcome(label, providerId, modelName, modelName, temp, attemptNumber,
                    null, null, null, null, "", "", "FAILED", 0L, null, null, null, false, exec);
        }

        static CandidateOutcome completed(String label, String providerId, double temp, int attemptNumber,
                                          GenerationResult gen, String extractedCode,
                                          String candidateStatus, ExecutionResult exec) {
            return new CandidateOutcome(label, providerId, gen.modelName(), gen.returnedModel(), temp,
                    attemptNumber, gen.strategyLabel(), gen.promptTemplateVersion(), gen.requestId(),
                    gen.finishReason(), gen.rawText(), extractedCode, candidateStatus,
                    gen.latencyMs(), gen.promptTokens(), gen.completionTokens(), gen.totalTokens(),
                    gen.demoMode(), exec);
        }
    }
}
