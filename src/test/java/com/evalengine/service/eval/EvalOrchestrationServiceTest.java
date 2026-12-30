package com.evalengine.service.eval;

import com.evalengine.config.AppProperties;
import com.evalengine.dto.CreateEvalRequest;
import com.evalengine.dto.ExecutionResult;
import com.evalengine.model.CorrectnessStatus;
import com.evalengine.model.EvalTask;
import com.evalengine.model.EvalTaskStatus;
import com.evalengine.model.ExecutionMode;
import com.evalengine.model.ModelResponse;
import com.evalengine.model.UserAccount;
import com.evalengine.repository.CandidateAttemptRepository;
import com.evalengine.repository.EvalTaskRepository;
import com.evalengine.repository.ModelResponseRepository;
import com.evalengine.repository.UserAccountRepository;
import com.evalengine.service.llm.GenerationResult;
import com.evalengine.service.llm.LlmClient;
import com.evalengine.service.llm.ProviderRegistryService;
import com.evalengine.service.sandbox.CodeExecutionClient;
import com.evalengine.service.sandbox.CodeExtractor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EvalOrchestrationServiceTest {

    private static final String PROMPT = "Print the sum from 1 through N";
    private static final String CLASS_NAME = "Main";

    @Mock private LlmClient client;
    @Mock private CodeExecutionClient executionClient;
    @Mock private EvalTaskRepository tasks;
    @Mock private ModelResponseRepository responses;
    @Mock private CandidateAttemptRepository attempts;
    @Mock private UserAccountRepository users;
    @Mock private ProviderRegistryService providerRegistry;
    @Mock private PlatformTransactionManager transactions;

    private EvalOrchestrationService service;
    private EvalTask storedTask;

    @BeforeEach
    void setUp() {
        var props = new AppProperties(
                "1.0.0",
                new AppProperties.LlmProperties("mock", "https://api.openai.com/v1/chat/completions", "", false,
                        "model-a", "model-b", "model-a,model-b", 1, 100, 30, 2, 1536, "model"),
                new AppProperties.SandboxProperties("local-unsafe", "", "", 5, 5, 65536, 4),
                new AppProperties.CorsProperties(""),
                new AppProperties.RateLimitProperties(false, 20, 30),
                new AppProperties.DemoProperties(false, "", "", "", "", "", "")
        );
        service = new EvalOrchestrationService(
                client, new CodeExtractor(), executionClient, tasks, responses, attempts, users,
                providerRegistry, transactions,
                Executors.newVirtualThreadPerTaskExecutor(), new Semaphore(4), props);
        lenient().when(transactions.getTransaction(any())).thenAnswer(inv -> new SimpleTransactionStatus());
        lenient().when(client.executionMode()).thenReturn(ExecutionMode.DEMO);
        lenient().when(providerRegistry.isModelAllowed(any())).thenReturn(true);
        lenient().when(providerRegistry.activeProviderId()).thenReturn("demo-catalog");
        lenient().when(attempts.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(responses.save(any())).thenAnswer(inv -> {
            ModelResponse mr = inv.getArgument(0);
            if (storedTask != null) {
                storedTask.addModelResponse(mr);
            }
            return mr;
        });

        var owner = new UserAccount();
        ReflectionTestUtils.setField(owner, "id", 1L);
        lenient().when(users.findById(1L)).thenReturn(Optional.of(owner));
        lenient().when(tasks.save(any())).thenAnswer(inv -> {
            EvalTask t = inv.getArgument(0);
            if (t.getId() == null) {
                ReflectionTestUtils.setField(t, "id", 42L);
            }
            storedTask = t;
            return t;
        });
        lenient().when(tasks.findById(42L)).thenAnswer(inv -> Optional.ofNullable(storedTask));
        lenient().when(tasks.findWithDetailsById(42L)).thenAnswer(inv -> Optional.ofNullable(storedTask));
    }

    @Test
    void generatesAndRunsBothVariantsConcurrentlyThenMarksEvaluated() {
        var genLatch = new CountDownLatch(2);
        var execLatch = new CountDownLatch(2);
        when(client.generateCode(PROMPT, CLASS_NAME, "model-a", 0.2, null, "A")).thenAnswer(inv -> {
            awaitBoth(genLatch);
            return new GenerationResult("```java\nclass Main {}\n```", "model-a", 10, 5, 8, 13, true);
        });
        when(client.generateCode(PROMPT, CLASS_NAME, "model-b", 0.8, null, "B")).thenAnswer(inv -> {
            awaitBoth(genLatch);
            return new GenerationResult("class Main { /* B */ }", "model-b", 12, null, null, null, true);
        });
        when(executionClient.execute("class Main {}", CLASS_NAME, List.of())).thenAnswer(inv -> {
            awaitBoth(execLatch);
            return new ExecutionResult(true, true, false, CorrectnessStatus.UNVERIFIED, "ok", "", 50, 15, List.of(), 0, 0);
        });
        when(executionClient.execute("class Main { /* B */ }", CLASS_NAME, List.of())).thenAnswer(inv -> {
            awaitBoth(execLatch);
            return new ExecutionResult(false, false, false, CorrectnessStatus.COMPILATION_ERROR, "", "err", 30, 0, List.of(), 0, 0);
        });
        when(responses.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        var actual = service.evaluateNow(new CreateEvalRequest(PROMPT, CLASS_NAME), 1L);

        assertEquals(EvalTaskStatus.EVALUATED, actual.getStatus());
        assertNotNull(actual.getCompletedAt());
        assertEquals(2, actual.getModelResponses().size());
        assertTrue(actual.getModelResponses().stream().anyMatch(r -> r.getCorrectnessStatus() == CorrectnessStatus.UNVERIFIED));
        assertTrue(actual.getModelResponses().stream().anyMatch(r -> r.getCorrectnessStatus() == CorrectnessStatus.COMPILATION_ERROR));
    }

    @Test
    void preservesSucceededCandidateBAsPartialWhenAFails() {
        when(client.generateCode(PROMPT, CLASS_NAME, "model-a", 0.2, null, "A"))
                .thenThrow(new IllegalStateException("Provider unavailable"));
        when(client.generateCode(PROMPT, CLASS_NAME, "model-b", 0.8, null, "B"))
                .thenReturn(new GenerationResult("class Main {}", "model-b", 5, null, null, null, true));
        when(executionClient.execute("class Main {}", CLASS_NAME, List.of()))
                .thenReturn(new ExecutionResult(true, true, false, CorrectnessStatus.UNVERIFIED, "ok", "", 10, 5, List.of(), 0, 0));

        var result = service.evaluateNow(new CreateEvalRequest(PROMPT, CLASS_NAME), 1L);

        assertEquals(EvalTaskStatus.PARTIAL, result.getStatus());
        assertEquals(1, result.getModelResponses().size());
        assertEquals("B", result.getModelResponses().getFirst().getVariantLabel());
        assertTrue(result.getFailureMessage().contains("Retry A"));
        assertNotNull(result.getCompletedAt());
    }

    @Test
    void transitionsTaskToFailedWhenBothCandidatesFail() {
        when(client.generateCode(PROMPT, CLASS_NAME, "model-a", 0.2, null, "A"))
                .thenThrow(new IllegalStateException("Timeout A"));
        when(client.generateCode(PROMPT, CLASS_NAME, "model-b", 0.8, null, "B"))
                .thenThrow(new IllegalStateException("Timeout B"));

        var result = service.evaluateNow(new CreateEvalRequest(PROMPT, CLASS_NAME), 1L);

        assertEquals(EvalTaskStatus.FAILED, result.getStatus());
        assertEquals(0, result.getModelResponses().size());
        assertNotNull(result.getCompletedAt());
    }

    @Test
    void recoversStuckTasksToFailedOnStartup() {
        var stuck = new EvalTask();
        stuck.setStatus(EvalTaskStatus.GENERATING);
        when(tasks.findAllByStatusIn(any())).thenReturn(List.of(stuck));

        service.recoverInterruptedEvaluations();

        assertEquals(EvalTaskStatus.FAILED, stuck.getStatus());
        assertTrue(stuck.getFailureMessage().contains("restart"));
    }

    private static void awaitBoth(CountDownLatch latch) throws InterruptedException {
        latch.countDown();
        assertTrue(latch.await(3, TimeUnit.SECONDS), "Both variants must start concurrently");
    }
}
