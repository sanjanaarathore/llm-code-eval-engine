import { describe, expect, it, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ThemeProvider } from '@/lib/theme';
import { ToastProvider } from '@/components/ui/Toast';
import { AuthProvider } from '@/context/AuthContext';
import { LoginPage } from '@/pages/LoginPage';
import { NewEvaluationPage } from '@/pages/NewEvaluationPage';
import { api } from '@/lib/api';

vi.mock('@/lib/api', async () => {
  const actual = await vi.importActual<typeof import('@/lib/api')>('@/lib/api');
  return {
    ...actual,
    api: {
      ...actual.api,
      me: vi.fn(),
      login: vi.fn(),
      systemStatus: vi.fn(),
      demoProblems: vi.fn(),
      createEval: vi.fn(),
    },
  };
});

function renderWithProviders(ui: React.ReactElement) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <ThemeProvider>
        <ToastProvider>
          <AuthProvider>
            <MemoryRouter>{ui}</MemoryRouter>
          </AuthProvider>
        </ToastProvider>
      </ThemeProvider>
    </QueryClientProvider>
  );
}

describe('LoginPage', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(api.me).mockRejectedValue(new Error('unauthenticated'));
    vi.mocked(api.systemStatus).mockResolvedValue({
      llmMode: 'mock',
      executionMode: 'DEMO',
      demoMode: true,
      demoSeedEnabled: false,
      sandboxMode: 'worker',
      sandboxAvailable: true,
      sandboxMessage: 'Healthy',
      databaseType: 'PostgreSQL',
      availableModels: ['demo-fast', 'demo-readable'],
      defaultModelA: 'demo-fast',
      defaultModelB: 'demo-readable',
      compileTimeoutSeconds: 5,
      execTimeoutSeconds: 5,
      appVersion: '1.0.0',
      outputComparisonPolicy: 'NORMALIZED',
    });
  });

  it('validates empty login fields and toggles password visibility', async () => {
    const user = userEvent.setup();
    renderWithProviders(<LoginPage />);

    expect(await screen.findByText('CodeBench AI')).toBeInTheDocument();
    expect(await screen.findByText('Demo Mode')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /sign in/i }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Username and password are required');

    const pwInput = screen.getByLabelText('Password');
    expect(pwInput).toHaveAttribute('type', 'password');
    await user.click(screen.getByRole('button', { name: /show password/i }));
    expect(pwInput).toHaveAttribute('type', 'text');
  });
});

describe('NewEvaluationPage', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(api.me).mockResolvedValue({
      id: 1,
      username: 'sanjana',
      email: 'sanjana@example.com',
      displayName: 'Sanjana Kumari',
      role: 'USER',
      preferredTheme: 'dark',
      defaultModelA: 'demo-fast',
      defaultModelB: 'demo-readable',
      defaultTemperatureA: 0.2,
      defaultTemperatureB: 0.8,
      createdAt: '2026-12-30T00:00:00Z',
    });
    vi.mocked(api.systemStatus).mockResolvedValue({
      llmMode: 'mock',
      executionMode: 'DEMO',
      demoMode: true,
      demoSeedEnabled: false,
      sandboxMode: 'worker',
      sandboxAvailable: true,
      sandboxMessage: 'Healthy',
      databaseType: 'PostgreSQL',
      availableModels: ['demo-fast', 'demo-readable'],
      defaultModelA: 'demo-fast',
      defaultModelB: 'demo-readable',
      compileTimeoutSeconds: 5,
      execTimeoutSeconds: 5,
      appVersion: '1.0.0',
      outputComparisonPolicy: 'NORMALIZED',
    });
    vi.mocked(api.demoProblems).mockResolvedValue([
      {
        id: 'sum-integers',
        title: 'Sum of Integers',
        category: 'Math',
        difficulty: 'Easy',
        prompt: 'Sum 1..N',
        className: 'SumIntegers',
        summaryA: 'Formula',
        summaryB: 'Loop',
        defaultTestCases: [{ name: 'Small', stdin: '10\n', expectedOutput: '55' }],
      },
    ]);
  });

  it('prefills prompt, class name, and test cases when selecting a catalog problem', async () => {
    const user = userEvent.setup();
    renderWithProviders(<NewEvaluationPage />);

    const select = await screen.findByLabelText('Example Problem Catalog');
    await waitFor(() => expect(screen.getByText(/Sum of Integers/)).toBeInTheDocument());

    await user.selectOptions(select, 'sum-integers');
    expect(screen.getByLabelText('Java Public Class Name')).toHaveValue('SumIntegers');
    expect(screen.getByLabelText('Coding Problem Prompt')).toHaveValue('Sum 1..N');
    expect(screen.getByLabelText('Expected Output (stdout)')).toHaveValue('55');
  });

  it('clears stale catalog ID and warns on leftover sample tests when prompt changes', async () => {
    const user = userEvent.setup();
    renderWithProviders(<NewEvaluationPage />);

    const select = await screen.findByLabelText('Example Problem Catalog');
    await waitFor(() => expect(screen.getByText(/Sum of Integers/)).toBeInTheDocument());

    await user.selectOptions(select, 'sum-integers');
    const promptInput = screen.getByLabelText('Coding Problem Prompt');
    await user.clear(promptInput);
    await user.type(promptInput, 'Compute GCD of two integers');

    expect(select).toHaveValue('');
    expect(await screen.findByText(/Catalog ID cleared because the prompt changed/i)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /Clear sample tests/i }));
    expect(screen.queryByLabelText('Expected Output (stdout)')).not.toBeInTheDocument();
  });

  it('shows demo mode disclaimer honestly', async () => {
    renderWithProviders(<NewEvaluationPage />);
    expect(await screen.findByText('Offline Demonstration Mode Active')).toBeInTheDocument();
  });
});
