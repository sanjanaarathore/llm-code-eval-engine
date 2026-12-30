import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  Activity,
  AlertCircle,
  CheckCircle2,
  Clock,
  Code2,
  Database,
  PlusSquare,
  RefreshCw,
} from 'lucide-react';
import {
  Area,
  AreaChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { api, IS_STATIC_DEMO } from '@/lib/api';
import { RECORDED_LOCAL_RUNS } from '@/lib/recordedLocalRun';
import { useTheme } from '@/lib/theme';
import { formatDateTime, formatDuration, formatPercent } from '@/lib/utils';
import { Button } from '@/components/ui/Button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/Card';
import { Badge, TaskStatusBadge } from '@/components/ui/Badge';
import { Skeleton } from '@/components/ui/Dialog';

export function DashboardPage() {
  const { theme } = useTheme();
  const tooltipStyle =
    theme === 'dark'
      ? { backgroundColor: 'rgb(17,22,33)', border: '1px solid rgb(38,48,68)', borderRadius: '6px', fontSize: '12px', color: '#f1f5f9' }
      : { backgroundColor: '#ffffff', border: '1px solid #e2e8f0', borderRadius: '6px', fontSize: '12px', color: '#0f172a' };
  const { data, isLoading, isError, refetch } = useQuery({
    queryKey: ['dashboard'],
    queryFn: ({ signal }) => api.dashboard(signal),
    refetchInterval: 10_000,
  });

  if (isLoading) {
    return (
      <div className="space-y-6">
        <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
          {Array.from({ length: 4 }).map((_, i) => (
            <Skeleton key={i} className="h-28" />
          ))}
        </div>
        <Skeleton className="h-80" />
      </div>
    );
  }

  if (isError || !data) {
    return (
      <Card>
        <CardContent className="flex flex-col items-center justify-center py-12 text-center space-y-3">
          <AlertCircle className="h-8 w-8 text-red-400" />
          <p className="text-sm font-medium text-textPrimary">Could not load dashboard metrics</p>
          <Button variant="outline" size="sm" onClick={() => void refetch()}>
            <RefreshCw className="h-3.5 w-3.5" />
            Retry
          </Button>
        </CardContent>
      </Card>
    );
  }

  const metrics = [
    {
      label: 'Total Evaluations',
      value: data.totalEvaluations,
      hint: `${data.demoEvaluations} demo · ${data.liveEvaluations} live`,
      icon: Activity,
    },
    {
      label: 'Successful Compilations',
      value: `${data.successfulCompilations} / ${data.totalModelResponses}`,
      hint: formatPercent(data.compilationRate) + ' compile rate',
      icon: Code2,
    },
    {
      label: 'Test Pass Rate',
      value: data.verifiedResponses > 0 ? formatPercent(data.testPassRate) : 'Unverified',
      hint:
        data.verifiedResponses > 0
          ? `${data.passedResponses} of ${data.verifiedResponses} verified runs`
          : 'Add test cases to verify correctness',
      icon: CheckCircle2,
    },
    {
      label: 'Dataset Records',
      value: data.availableDatasetRecords,
      hint: `${data.completedReviews} reviewed · ${data.pendingReviews} pending`,
      icon: Database,
    },
  ];

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-xl font-semibold tracking-tight text-textPrimary">Dashboard</h1>
          <p className="text-sm text-textMuted">
            Live overview of evaluations, correctness checks, reviews, and exportable preference records.
          </p>
        </div>
        <div className="flex items-center gap-2">
          <Link to="/reviews">
            <Button variant="outline" size="sm">
              Review Queue ({data.pendingReviews})
            </Button>
          </Link>
          <Link to="/evals/new">
            <Button size="sm">
              <PlusSquare className="h-4 w-4" />
              New Evaluation
            </Button>
          </Link>
        </div>
      </div>

      {/* KPI cards */}
      <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
        {metrics.map(({ label, value, hint, icon: Icon }) => (
          <Card key={label}>
            <CardContent className="pt-5 flex items-start justify-between gap-3">
              <div className="space-y-1 min-w-0">
                <p className="text-xs font-medium text-textMuted">{label}</p>
                <p className="text-2xl font-semibold tracking-tight text-textPrimary">{value}</p>
                <p className="text-[11px] text-textMuted truncate">{hint}</p>
              </div>
              <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-md border border-borderSubtle bg-surfaceElevated text-accent">
                <Icon className="h-4 w-4" />
              </div>
            </CardContent>
          </Card>
        ))}
      </div>

      {/* Secondary strip */}
      <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-xs">
        <div className="rounded-md border border-borderSubtle bg-surface px-4 py-3 flex items-center justify-between">
          <span className="text-textMuted">Pending Reviews</span>
          <span className="font-semibold text-blue-400">{data.pendingReviews}</span>
        </div>
        <div className="rounded-md border border-borderSubtle bg-surface px-4 py-3 flex items-center justify-between">
          <span className="text-textMuted">Completed Reviews</span>
          <span className="font-semibold text-emerald-400">{data.completedReviews}</span>
        </div>
        <div className="rounded-md border border-borderSubtle bg-surface px-4 py-3 flex items-center justify-between">
          <span className="text-textMuted">Avg Execution</span>
          <span className="font-semibold text-textPrimary inline-flex items-center gap-1">
            <Clock className="h-3 w-3 text-textMuted" />
            {data.avgExecutionTimeMs !== null ? formatDuration(data.avgExecutionTimeMs) : '—'}
          </span>
        </div>
        <div className="rounded-md border border-borderSubtle bg-surface px-4 py-3 flex items-center justify-between">
          <span className="text-textMuted">Failed / Active</span>
          <span className="font-semibold text-textPrimary">
            <span className="text-red-400">{data.failedCount}</span> /{' '}
            <span className="text-violet-400">{data.activeCount}</span>
          </span>
        </div>
      </div>

      {/* Activity + Model Comparison */}
      <div className="grid grid-cols-1 xl:grid-cols-3 gap-6">
        <Card className="xl:col-span-2">
          <CardHeader>
            <CardTitle>Evaluation Activity</CardTitle>
            <CardDescription>Daily evaluations created and reviews completed</CardDescription>
          </CardHeader>
          <CardContent>
            {data.activityTrend.length === 0 ? (
              <div className="h-64 flex flex-col items-center justify-center text-center text-sm text-textMuted">
                <p>No evaluations recorded yet.</p>
                <Link to="/evals/new" className="mt-2 text-xs text-accent hover:underline">
                  Run your first evaluation
                </Link>
              </div>
            ) : (
              <div className="h-64 w-full">
                <ResponsiveContainer width="100%" height="100%">
                  <AreaChart data={data.activityTrend}>
                    <CartesianGrid strokeDasharray="3 3" stroke="rgba(148,163,184,0.15)" />
                    <XAxis dataKey="date" stroke="#7888a1" fontSize={11} />
                    <YAxis stroke="#7888a1" fontSize={11} allowDecimals={false} />
                    <Tooltip contentStyle={tooltipStyle} />
                    <Area
                      type="monotone"
                      dataKey="evaluations"
                      name="Evaluations"
                      stroke="#3b82f6"
                      fill="#3b82f6"
                      fillOpacity={0.18}
                      isAnimationActive={false}
                    />
                    <Area
                      type="monotone"
                      dataKey="reviewed"
                      name="Reviewed"
                      stroke="#10b981"
                      fill="#10b981"
                      fillOpacity={0.15}
                      isAnimationActive={false}
                    />
                  </AreaChart>
                </ResponsiveContainer>
              </div>
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Model Comparison</CardTitle>
            <CardDescription>Observed compile rate and human preference wins</CardDescription>
          </CardHeader>
          <CardContent className="space-y-3">
            {data.modelComparison.length === 0 ? (
              <p className="py-10 text-center text-xs text-textMuted">
                No model response metrics yet.
              </p>
            ) : (
              data.modelComparison.map((model) => (
                <div
                  key={model.modelName}
                  className="rounded-md border border-borderSubtle bg-bg/50 p-3 space-y-2"
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-mono text-xs font-medium text-textPrimary truncate">
                      {model.modelName}
                    </span>
                    <Badge variant="info">{model.totalResponses} runs</Badge>
                  </div>
                  <div className="grid grid-cols-3 gap-2 text-[11px]">
                    <div>
                      <p className="text-textMuted">Compile</p>
                      <p className="font-semibold text-textPrimary">
                        {formatPercent(model.compileRate)}
                      </p>
                    </div>
                    <div>
                      <p className="text-textMuted">Win Rate</p>
                      <p className="font-semibold text-emerald-400">
                        {model.wins + model.losses > 0 ? formatPercent(model.winRate) : 'N/A'}
                      </p>
                    </div>
                    <div>
                      <p className="text-textMuted">Avg Run</p>
                      <p className="font-semibold text-textPrimary">
                        {formatDuration(model.avgExecutionTimeMs)}
                      </p>
                    </div>
                  </div>
                </div>
              ))
            )}
          </CardContent>
        </Card>
      </div>

      {/* Recent Evaluations */}
      <Card>
        <CardHeader className="flex-row items-center justify-between">
          <div>
            <CardTitle>Recent Evaluations</CardTitle>
            <CardDescription>Latest tasks scoped to your workspace</CardDescription>
          </div>
          <Link to="/history" className="text-xs font-medium text-accent hover:underline">
            View all
          </Link>
        </CardHeader>
        <CardContent className="p-0">
          {data.recentEvaluations.length === 0 ? (
            <div className="py-12 text-center text-sm text-textMuted">
              No evaluations yet. Create one to compare Java solutions.
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-borderSubtle text-[11px] uppercase tracking-wider text-textMuted bg-surfaceElevated/40">
                  <tr>
                    <th className="px-5 py-3">Class / Prompt</th>
                    <th className="px-4 py-3">Mode</th>
                    <th className="px-4 py-3">Status</th>
                    <th className="px-4 py-3">Models</th>
                    <th className="px-4 py-3">Review</th>
                    <th className="px-4 py-3">Created</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-borderSubtle/60">
                  {data.recentEvaluations.map((task) => (
                    <tr
                      key={task.id}
                      className="hover:bg-surfaceElevated/40 transition-colors"
                    >
                      <td className="px-5 py-3 max-w-sm">
                        <Link
                          to={`/evals/${task.id}`}
                          className="font-medium text-textPrimary hover:text-accent block truncate"
                        >
                          {task.className}
                        </Link>
                        <p className="text-[11px] text-textMuted truncate">{task.prompt}</p>
                      </td>
                      <td className="px-4 py-3">
                        <Badge variant={task.executionMode === 'DEMO' ? 'warning' : 'success'}>
                          {task.executionMode}
                        </Badge>
                      </td>
                      <td className="px-4 py-3">
                        <TaskStatusBadge status={task.status} />
                      </td>
                      <td className="px-4 py-3 font-mono text-[11px] text-textSecondary">
                        {task.modelA} vs {task.modelB}
                      </td>
                      <td className="px-4 py-3 text-textSecondary">
                        {task.review ? `Preferred ${task.review.preferredVariant}` : 'Pending'}
                      </td>
                      <td className="px-4 py-3 text-textMuted whitespace-nowrap">
                        {formatDateTime(task.createdAt)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </CardContent>
      </Card>

      {IS_STATIC_DEMO && RECORDED_LOCAL_RUNS.length > 0 && (
        <Card>
          <CardHeader>
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <CardTitle className="flex items-center gap-2">
                  Recorded Local Run
                  <Badge variant="info">qwen2.5-coder:3b · Verified</Badge>
                </CardTitle>
                <CardDescription>
                  Read-only replay of an actual local Ollama + isolated Docker sandbox-worker run (separate from interactive demo fixtures).
                </CardDescription>
              </div>
              <span className="font-mono text-[11px] text-textMuted">
                digest {RECORDED_LOCAL_RUNS[0].modelDigest} · {RECORDED_LOCAL_RUNS[0].recordedAt}
              </span>
            </div>
          </CardHeader>
          <CardContent className="space-y-4 text-xs">
            <div className="space-y-1">
              <p className="font-semibold text-textPrimary">{RECORDED_LOCAL_RUNS[0].problemTitle}</p>
              <p className="text-textMuted">{RECORDED_LOCAL_RUNS[0].prompt}</p>
              <p className="text-[11px] text-textMuted">
                Hardware: {RECORDED_LOCAL_RUNS[0].hardware} · Mode: {RECORDED_LOCAL_RUNS[0].comparisonMode}
              </p>
            </div>
            <div className="grid grid-cols-1 xl:grid-cols-2 gap-4">
              {RECORDED_LOCAL_RUNS[0].variants.map((v) => (
                <div key={v.label} className="rounded-md border border-borderSubtle bg-bg/50 p-3 space-y-2">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <span className="font-medium text-textPrimary">
                      Variant {v.label} · {v.strategy} ({v.templateVersion})
                    </span>
                    <Badge variant={v.status === 'PASSED' ? 'success' : 'danger'}>
                      {v.status} ({v.passedCount}/{v.totalCount})
                    </Badge>
                  </div>
                  <p className="text-[11px] text-textMuted font-mono">
                    gen {v.genMs}ms · compile {v.compileMs}ms · exec {v.execMs}ms · {v.tokens} tokens
                  </p>
                  {v.errorSummary && (
                    <p className="text-[11px] text-red-400">{v.errorSummary}</p>
                  )}
                  <pre className="max-h-56 overflow-auto rounded bg-surface p-2.5 font-mono text-[11px] text-textSecondary">
                    {v.code}
                  </pre>
                </div>
              ))}
            </div>
          </CardContent>
        </Card>
      )}
    </div>
  );
}
