package com.evalengine.service.eval;

import com.evalengine.dto.ExecutionResult;
import com.evalengine.model.EvalTask;
import com.evalengine.model.EvalTaskStatus;
import com.evalengine.model.ModelResponse;
import com.evalengine.repository.EvalTaskRepository;
import com.evalengine.repository.ModelResponseRepository;
import com.evalengine.service.llm.LlmClient;
import com.evalengine.service.sandbox.CodeExtractor;
import com.evalengine.service.sandbox.JavaSandboxRunner;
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
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EvalOrchestrationServiceTest {

    private static final String PROMPT = "Print the sum from 1 through 1000";
    private static final String CLASS_NAME = "Main";
    private static final String CODE_A = "public class Main { /* A */ }";
    private static final String CODE_B = "public class Main { /* B */ }";

    @Mock private LlmClient client;
    @Mock private JavaSandboxRunner runner;
    @Mock private EvalTaskRepository tasks;
    @Mock private ModelResponseRepository responses;
    @Mock private PlatformTransactionManager transactions;

    private EvalOrchestrationService service;

    @BeforeEach
    void setUp() {
        service = new EvalOrchestrationService(client, new CodeExtractor(), runner, tasks, responses,
                transactions, "model-a", "model-b");
        when(transactions.getTransaction(any())).thenAnswer(invocation -> new SimpleTransactionStatus());
    }

    @Test
    void generatesAndRunsBothVariantsConcurrentlyThenSavesBothBeforeMarkingEvaluated() {
        var storedTask = new EvalTask();
        var generationStarted = new CountDownLatch(2);
        var executionStarted = new CountDownLatch(2);
        when(tasks.save(any())).thenAnswer(invocation -> {
            EvalTask task = invocation.getArgument(0);
            if (task.getId() == null) {
                assertEquals(EvalTaskStatus.PENDING, task.getStatus());
                ReflectionTestUtils.setField(task, "id", 42L);
            } else {
                assertEquals(EvalTaskStatus.EVALUATED, task.getStatus());
            }
            return task;
        });
        when(tasks.findById(42L)).thenReturn(Optional.of(storedTask));
        ReflectionTestUtils.setField(storedTask, "id", 42L);
        when(client.generateCode(PROMPT, CLASS_NAME, "model-a", 0.2)).thenAnswer(invocation -> {
            awaitBoth(generationStarted);
            return "```java\n" + CODE_A + "\n```";
        });
        when(client.generateCode(PROMPT, CLASS_NAME, "model-b", 0.8)).thenAnswer(invocation -> {
            awaitBoth(generationStarted);
            return CODE_B;
        });
        when(runner.run(CODE_A, CLASS_NAME)).thenAnswer(invocation -> {
            awaitBoth(executionStarted);
            return new ExecutionResult(true, true, "500500", "", 15);
        });
        when(runner.run(CODE_B, CLASS_NAME)).thenAnswer(invocation -> {
            awaitBoth(executionStarted);
            return new ExecutionResult(false, false, "", "compile error", 0);
        });
        when(responses.saveAll(any())).thenAnswer(invocation -> {
            assertEquals(EvalTaskStatus.PENDING, storedTask.getStatus());
            return invocation.getArgument(0);
        });

        var actual = service.evaluate(PROMPT, CLASS_NAME);

        assertSame(storedTask, actual);
        assertEquals(EvalTaskStatus.EVALUATED, actual.getStatus());
        var variants = actual.getModelResponses();
        assertEquals(List.of("A", "B"), variants.stream().map(ModelResponse::getVariantLabel).toList());
        var variantA = variants.getFirst();
        assertSame(actual, variantA.getEvalTask());
        assertEquals("model-a", variantA.getModelName());
        assertEquals(CODE_A, variantA.getGeneratedCode());
        assertTrue(variantA.isCompiled());
        assertTrue(variantA.isPassed());
        assertEquals("500500", variantA.getStdout());
        assertEquals(15, variantA.getExecutionTimeMs());
        assertFalse(variants.getLast().isCompiled());
        assertFalse(variants.getLast().isPassed());
        assertEquals("compile error", variants.getLast().getErrorMessage());
        var order = inOrder(tasks, transactions, client, responses);
        order.verify(tasks).save(any());
        order.verify(transactions).commit(any());
        order.verify(client).generateCode(PROMPT, CLASS_NAME, "model-a", 0.2);
        order.verify(tasks).findById(42L);
        order.verify(responses).saveAll(variants);
        order.verify(tasks).save(actual);
        order.verify(transactions).commit(any());
    }

    @Test
    void leavesCommittedTaskPendingIfGenerationFails() {
        when(tasks.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(client.generateCode(PROMPT, CLASS_NAME, "model-a", 0.2))
                .thenThrow(new IllegalStateException("Provider unavailable"));
        when(client.generateCode(PROMPT, CLASS_NAME, "model-b", 0.8)).thenReturn(CODE_B);
        when(runner.run(CODE_B, CLASS_NAME)).thenReturn(new ExecutionResult(true, true, "", "", 2));

        var exception = assertThrows(CompletionException.class, () -> service.evaluate(PROMPT, CLASS_NAME));

        assertEquals("Provider unavailable", exception.getCause().getMessage());
        verify(tasks).save(argThat(task -> task.getStatus() == EvalTaskStatus.PENDING));
        verify(transactions).commit(any());
        verifyNoInteractions(responses);
    }

    private static void awaitBoth(CountDownLatch latch) throws InterruptedException {
        latch.countDown();
        assertTrue(latch.await(3, TimeUnit.SECONDS), "Both variants must start before either can finish");
    }
}
