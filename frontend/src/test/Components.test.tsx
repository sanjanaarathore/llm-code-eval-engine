import { describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ThemeProvider } from '@/lib/theme';
import { ToastProvider } from '@/components/ui/Toast';
import { CodePanel } from '@/components/code/CodePanel';
import { ReviewPanel } from '@/pages/EvaluationDetailPage';
import type { EvalTaskResponse, ModelResponseDto } from '@/lib/types';

const sampleResponse: ModelResponseDto = {
  id: 1,
  variantLabel: 'A',
  modelName: 'demo-fast',
  temperature: 0.2,
  generatedCode: 'public class SumIntegers { public static void main(String[] args) {} }',
  compiled: true,
  executionSucceeded: true,
  passed: true,
  correctnessStatus: 'PASSED',
  stdout: '55\n',
  errorMessage: '',
  compilationTimeMs: 120,
  executionTimeMs: 35,
  generationLatencyMs: 2,
  promptTokens: null,
  completionTokens: null,
  totalTokens: null,
  passedTestCount: 2,
  totalTestCount: 2,
  demoMode: true,
  testResults: [
    {
      id: 10,
      ordinalIndex: 0,
      name: 'Small N',
      stdin: '10\n',
      expectedOutput: '55',
      actualOutput: '55\n',
      passed: true,
      status: 'PASSED',
      errorMessage: '',
      executionTimeMs: 18,
    },
  ],
};

const sampleTask: EvalTaskResponse = {
  id: 7,
  prompt: 'Sum 1..N',
  className: 'SumIntegers',
  status: 'EVALUATED',
  executionMode: 'DEMO',
  problemId: 'sum-integers',
  modelA: 'demo-fast',
  modelB: 'demo-readable',
  temperatureA: 0.2,
  temperatureB: 0.8,
  failureMessage: null,
  attemptCount: 1,
  ownerUsername: 'sanjana',
  createdAt: '2026-12-30T00:00:00Z',
  updatedAt: '2026-12-30T00:00:00Z',
  startedAt: '2026-12-30T00:00:00Z',
  completedAt: '2026-12-30T00:00:01Z',
  testCases: [],
  modelResponses: [sampleResponse],
  review: null,
};

function wrap(node: React.ReactElement) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <ThemeProvider>
        <ToastProvider>
          <MemoryRouter>{node}</MemoryRouter>
        </ToastProvider>
      </ThemeProvider>
    </QueryClientProvider>
  );
}

describe('CodePanel', () => {
  it('displays code, model metadata, test results, and correctness badge', () => {
    wrap(<CodePanel response={sampleResponse} />);
    expect(screen.getByText('Solution A')).toBeInTheDocument();
    expect(screen.getByText('demo-fast')).toBeInTheDocument();
    expect(screen.getByText('2 / 2 tests passed')).toBeInTheDocument();
    expect(screen.getByTestId('monaco-editor')).toHaveTextContent('SumIntegers');
  });
});

describe('ReviewPanel', () => {
  it('validates preference selection before submitting', async () => {
    const user = userEvent.setup();
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response('{}', { status: 200 }));
    wrap(<ReviewPanel task={sampleTask} />);

    await user.type(screen.getByLabelText('Written Rationale'), 'Formula is O(1).');
    await user.click(screen.getByRole('button', { name: /submit review/i }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Select Solution A, Solution B, or Tie');
  });
});
