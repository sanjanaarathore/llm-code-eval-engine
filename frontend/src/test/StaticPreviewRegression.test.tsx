import { describe, expect, it, beforeEach } from 'vitest';
import { matchStaticDemoProblem, STATIC_DEMO_PROBLEMS } from '@/lib/demoProblems';
import { staticDemoApi, resetStaticPreviewState } from '@/lib/staticDemoApi';
import { ApiError } from '@/lib/errors';

describe('Static preview honesty regressions', () => {
  beforeEach(() => {
    window.localStorage.clear();
    resetStaticPreviewState();
  });

  it('rejects unrelated custom prompt like GCD instead of returning Sum of Integers', async () => {
    expect(matchStaticDemoProblem('Compute the GCD of two non-negative integers', undefined)).toBeUndefined();
    expect(matchStaticDemoProblem('Compute the sum and GCD of two integers', undefined)).toBeUndefined();

    await expect(
      staticDemoApi.createEval({
        prompt: 'Compute the GCD of two non-negative integers and print it.',
        className: 'GcdSolver',
      })
    ).rejects.toBeInstanceOf(ApiError);

    try {
      await staticDemoApi.createEval({
        prompt: 'Compute the GCD of two non-negative integers and print it.',
        className: 'GcdSolver',
      });
    } catch (err) {
      expect(err).toBeInstanceOf(ApiError);
      expect((err as ApiError).status).toBe(400);
      expect((err as ApiError).message).toContain('curated catalog problems');
    }
  });

  it('never flips compiled flag to true when test cases are added or edited in static preview', async () => {
    const sumProblem = STATIC_DEMO_PROBLEMS[0];
    const defaultTask = await staticDemoApi.createEval({
      prompt: sumProblem.prompt,
      className: sumProblem.className,
      problemId: sumProblem.id,
      testCases: sumProblem.defaultTestCases,
    });
    const customTestTask = await staticDemoApi.createEval({
      prompt: sumProblem.prompt,
      className: sumProblem.className,
      problemId: sumProblem.id,
      testCases: [{ name: 'Edited', stdin: '5\n', expectedOutput: '15' }],
    });

    for (const task of [defaultTask, customTestTask]) {
      for (const resp of task.modelResponses) {
        expect(resp.compiled).toBe(false);
        expect(resp.executionSucceeded).toBe(false);
        expect(resp.passed).toBe(false);
        expect(resp.correctnessStatus).toBe('NOT_RUN');
        expect(resp.generationLatencyMs).toBe(0);
        expect(resp.passedTestCount).toBe(0);
        expect(resp.stdout).toBe('');
        resp.testResults.forEach((tr) => {
          expect(tr.status).toBe('NOT_RUN');
          expect(tr.passed).toBe(false);
        });
      }
    }
  });

  it('migrates legacy v1 localStorage records safely to NOT_RUN', async () => {
    window.localStorage.setItem(
      'evalengine-static-demo-state-v1',
      JSON.stringify({
        nextTaskId: 2,
        nextExportId: 1,
        exports: [],
        tasks: [
          {
            id: 1,
            prompt: 'old',
            className: 'Old',
            status: 'EVALUATED',
            executionMode: 'DEMO',
            problemId: 'sum-integers',
            modelA: 'demo-fast',
            modelB: 'demo-readable',
            temperatureA: 0.2,
            temperatureB: 0.8,
            failureMessage: null,
            attemptCount: 1,
            ownerUsername: 'demo-visitor',
            createdAt: new Date().toISOString(),
            updatedAt: new Date().toISOString(),
            startedAt: null,
            completedAt: null,
            testCases: [],
            review: null,
            modelResponses: [
              {
                id: 11,
                variantLabel: 'A',
                modelName: 'demo-fast',
                temperature: 0.2,
                generatedCode: 'class Old {}',
                compiled: true,
                executionSucceeded: true,
                passed: false,
                correctnessStatus: 'UNVERIFIED',
                stdout: '55',
                errorMessage: '',
                compilationTimeMs: 0,
                executionTimeMs: 0,
                generationLatencyMs: 1,
                promptTokens: null,
                completionTokens: null,
                totalTokens: null,
                passedTestCount: 0,
                totalTestCount: 0,
                demoMode: true,
                testResults: [],
              },
            ],
          },
        ],
      })
    );
    window.localStorage.removeItem('codebench-static-preview-state-v2');
    const migrated = await staticDemoApi.getEval(1);
    expect(migrated.modelResponses[0].compiled).toBe(false);
    expect(migrated.modelResponses[0].correctnessStatus).toBe('NOT_RUN');
    expect(migrated.modelResponses[0].generationLatencyMs).toBe(0);
    expect(migrated.modelResponses[0].stdout).toBe('');
  });
});
