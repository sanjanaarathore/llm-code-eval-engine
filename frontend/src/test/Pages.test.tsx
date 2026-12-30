import { describe, expect, it, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ThemeProvider } from '@/lib/theme';
import { ToastProvider } from '@/components/ui/Toast';
import { AuthProvider } from '@/context/AuthContext';
import { ProtectedRoute } from '@/components/ProtectedRoute';
import { DatasetsPage } from '@/pages/DatasetsPage';
import { AnalyticsPage } from '@/pages/AnalyticsPage';
import { SettingsPage } from '@/pages/SettingsPage';
import { api } from '@/lib/api';

vi.mock('@/lib/api', async () => {
  const actual = await vi.importActual<typeof import('@/lib/api')>('@/lib/api');
  return {
    ...actual,
    api: {
      ...actual.api,
      me: vi.fn(),
      previewDataset: vi.fn(),
      exportHistory: vi.fn(),
      analytics: vi.fn(),
      systemStatus: vi.fn(),
    },
  };
});

function renderRoutes(initialPath: string, element: React.ReactElement) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <ThemeProvider>
        <ToastProvider>
          <AuthProvider>
            <MemoryRouter initialEntries={[initialPath]}>
              <Routes>
                <Route path="/login" element={<div>Login Gate</div>} />
                <Route path={initialPath} element={element} />
              </Routes>
            </MemoryRouter>
          </AuthProvider>
        </ToastProvider>
      </ThemeProvider>
    </QueryClientProvider>
  );
}

describe('ProtectedRoute & Additional Pages', () => {
  beforeEach(() => {
    vi.resetAllMocks();
  });

  it('redirects unauthenticated users to login', async () => {
    vi.mocked(api.me).mockRejectedValue(new Error('401'));
    renderRoutes('/private', <ProtectedRoute><div>Secret Content</div></ProtectedRoute>);
    expect(await screen.findByText('Login Gate')).toBeInTheDocument();
  });

  it('renders dataset validation summary and JSONL preview', async () => {
    vi.mocked(api.me).mockResolvedValue({
      id: 1,
      username: 'sanjana',
      email: 's@example.com',
      displayName: 'Sanjana',
      role: 'USER',
      preferredTheme: 'dark',
      defaultModelA: 'demo-fast',
      defaultModelB: 'demo-readable',
      defaultTemperatureA: 0.2,
      defaultTemperatureB: 0.8,
      createdAt: '2026-12-30T00:00:00Z',
    });
    vi.mocked(api.previewDataset).mockResolvedValue({
      format: 'dpo',
      totalRecords: 1,
      previewLines: ['{"prompt":"Sum","chosen":"A","rejected":"B"}'],
      truncated: false,
      validation: {
        valid: true,
        totalRecords: 1,
        excludedTies: 2,
        excludedIncomplete: 1,
        failedPreferredCount: 0,
        invalidJsonLines: 0,
        warnings: [],
      },
    });
    vi.mocked(api.exportHistory).mockResolvedValue([]);

    renderRoutes('/datasets', <DatasetsPage />);
    expect(await screen.findByText('Valid JSONL')).toBeInTheDocument();
    expect(await screen.findByText(/"chosen":"A"/)).toBeInTheDocument();
    expect(screen.getByText('2')).toBeInTheDocument();
  });

  it('flags small sample sizes honestly on AnalyticsPage', async () => {
    vi.mocked(api.me).mockResolvedValue({
      id: 1,
      username: 'sanjana',
      email: 's@example.com',
      displayName: 'Sanjana',
      role: 'USER',
      preferredTheme: 'dark',
      defaultModelA: 'demo-fast',
      defaultModelB: 'demo-readable',
      defaultTemperatureA: 0.2,
      defaultTemperatureB: 0.8,
      createdAt: '2026-12-30T00:00:00Z',
    });
    vi.mocked(api.analytics).mockResolvedValue({
      summary: {
        totalEvaluations: 2,
        demoEvaluations: 2,
        liveEvaluations: 0,
        evaluatedCount: 0,
        pendingReviews: 0,
        completedReviews: 2,
        failedCount: 0,
        cancelledCount: 0,
        activeCount: 0,
        successfulCompilations: 4,
        totalModelResponses: 4,
        compilationRate: 100,
        verifiedResponses: 4,
        passedResponses: 4,
        testPassRate: 100,
        avgExecutionTimeMs: 42,
        availableDatasetRecords: 2,
        recentEvaluations: [],
        activityTrend: [],
        modelComparison: [],
      },
      preferenceDistribution: [{ label: 'Solution A', count: 2 }],
      scoreDistribution: [],
      failureCategories: [],
      datasetGrowth: [],
      metricDefinitions: {
        'Model Win Rate': 'wins / (wins + losses)',
      },
    });

    renderRoutes('/analytics', <AnalyticsPage />);
    expect(await screen.findByText(/Small sample size/)).toBeInTheDocument();
    expect(screen.getByText('Metric Definitions')).toBeInTheDocument();
  });

  it('displays runtime worker health without secrets on SettingsPage', async () => {
    vi.mocked(api.me).mockResolvedValue({
      id: 1,
      username: 'sanjana',
      email: 's@example.com',
      displayName: 'Sanjana',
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
      sandboxAvailable: false,
      sandboxMessage: 'Sandbox worker unreachable.',
      databaseType: 'PostgreSQL',
      availableModels: ['demo-fast'],
      defaultModelA: 'demo-fast',
      defaultModelB: 'demo-readable',
      compileTimeoutSeconds: 5,
      execTimeoutSeconds: 5,
      appVersion: '1.0.0',
      outputComparisonPolicy: 'NORMALIZED',
    });

    renderRoutes('/settings', <SettingsPage />);
    expect(await screen.findByText('Sandbox worker unreachable.')).toBeInTheDocument();
    expect(screen.getByText('PostgreSQL')).toBeInTheDocument();
  });
});
