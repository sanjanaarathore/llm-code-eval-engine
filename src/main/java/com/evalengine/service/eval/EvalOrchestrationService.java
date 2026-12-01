package com.evalengine.service.eval;

import com.evalengine.model.EvalTask;
import com.evalengine.model.EvalTaskStatus;
import com.evalengine.model.ModelResponse;
import com.evalengine.repository.EvalTaskRepository;
import com.evalengine.repository.ModelResponseRepository;
import com.evalengine.service.llm.LlmClient;
import com.evalengine.service.sandbox.CodeExtractor;
import com.evalengine.service.sandbox.JavaSandboxRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import javax.lang.model.SourceVersion;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;

/** Coordinates concurrent A/B generation and evaluation and persists the results. */
@Service
public class EvalOrchestrationService {

    private final LlmClient llmClient;
    private final CodeExtractor codeExtractor;
    private final JavaSandboxRunner sandboxRunner;
    private final EvalTaskRepository tasks;
    private final ModelResponseRepository responses;
    private final TransactionTemplate transaction;
    private final String modelA;
    private final String modelB;

    /** Creates the orchestrator with generation, execution, and persistence dependencies. */
    public EvalOrchestrationService(LlmClient llmClient, CodeExtractor codeExtractor, JavaSandboxRunner sandboxRunner,
                                    EvalTaskRepository tasks, ModelResponseRepository responses,
                                    PlatformTransactionManager transactionManager,
                                    @Value("${eval.llm.model-a}") String modelA,
                                    @Value("${eval.llm.model-b}") String modelB) {
        this.llmClient = llmClient;
        this.codeExtractor = codeExtractor;
        this.sandboxRunner = sandboxRunner;
        this.tasks = tasks;
        this.responses = responses;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.modelA = modelA;
        this.modelB = modelB;
    }

    /**
     * Persists a pending task, evaluates the variants, and commits both results with the completed task.
     * A generation failure leaves the task pending.
     */
    public EvalTask evaluate(String prompt, String className) {
        if (prompt == null || prompt.isBlank()) {
            throw new IllegalArgumentException("A coding prompt is required.");
        }
        if (className == null || !SourceVersion.isIdentifier(className)
                || SourceVersion.isKeyword(className, SourceVersion.RELEASE_21)) {
            throw new IllegalArgumentException("A simple Java class name is required.");
        }

        var pending = new EvalTask();
        pending.setPrompt(prompt);
        pending.setClassName(className);
        var task = transaction.execute(status -> tasks.save(pending));
        var variants = evaluateVariants(prompt, className);
        return transaction.execute(status -> completeTask(task.getId(), variants));
    }

    private List<ModelResponse> evaluateVariants(String prompt, String className) {
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var variantA = CompletableFuture.supplyAsync(
                    () -> evaluateVariant(prompt, className, "A", modelA, 0.2), executor);
            var variantB = CompletableFuture.supplyAsync(
                    () -> evaluateVariant(prompt, className, "B", modelB, 0.8), executor);
            return variantA.thenCombine(variantB, List::of).join();
        }
    }

    private ModelResponse evaluateVariant(String prompt, String className, String label,
                                          String modelName, double temperature) {
        var code = codeExtractor.extract(llmClient.generateCode(prompt, className, modelName, temperature));
        var result = sandboxRunner.run(code, className);

        var response = new ModelResponse();
        response.setVariantLabel(label);
        response.setModelName(modelName);
        response.setGeneratedCode(code);
        response.setCompiled(result.compiled());
        response.setPassed(result.passed());
        response.setStdout(result.stdout());
        response.setErrorMessage(result.errorMessage());
        response.setExecutionTimeMs(result.executionTimeMs());
        return response;
    }

    private EvalTask completeTask(Long taskId, List<ModelResponse> variants) {
        var task = tasks.findById(taskId).orElseThrow();
        variants.forEach(task::addModelResponse);
        responses.saveAll(variants);
        task.setStatus(EvalTaskStatus.EVALUATED);
        return tasks.save(task);
    }
}
