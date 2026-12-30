import { useQuery } from '@tanstack/react-query';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Legend,
  Line,
  LineChart,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { Info } from 'lucide-react';
import { api } from '@/lib/api';
import { useTheme } from '@/lib/theme';
import { formatDuration, formatPercent } from '@/lib/utils';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/Card';
import { Badge } from '@/components/ui/Badge';
import { Skeleton } from '@/components/ui/Dialog';

const PIE_COLORS = ['#3b82f6', '#8b5cf6', '#f59e0b'];

export function AnalyticsPage() {
  const { theme } = useTheme();
  const { data, isLoading, isError, refetch } = useQuery({
    queryKey: ['analytics'],
    queryFn: ({ signal }) => api.analytics(signal),
  });
  const tooltipStyle =
    theme === 'dark'
      ? { backgroundColor: 'rgb(17,22,33)', border: '1px solid rgb(38,48,68)', borderRadius: '6px', fontSize: '12px', color: '#f1f5f9' }
      : { backgroundColor: '#ffffff', border: '1px solid #e2e8f0', borderRadius: '6px', fontSize: '12px', color: '#0f172a' };

  if (isLoading) {
    return (
      <div className="space-y-6">
        <Skeleton className="h-12 w-72" />
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          <Skeleton className="h-72" />
          <Skeleton className="h-72" />
          <Skeleton className="h-72" />
          <Skeleton className="h-72" />
        </div>
      </div>
    );
  }

  if (isError || !data) {
    return (
      <Card>
        <CardContent className="py-12 text-center space-y-3">
          <p className="text-sm text-red-500 dark:text-red-400">Could not load analytics data.</p>
          <button
            type="button"
            onClick={() => void refetch()}
            className="text-xs font-medium text-accent hover:underline"
          >
            Retry
          </button>
        </CardContent>
      </Card>
    );
  }

  const { summary } = data;
  const smallSample = summary.completedReviews < 5;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-xl font-semibold tracking-tight text-textPrimary">Analytics</h1>
          <p className="text-sm text-textMuted">
            Empirical metrics computed directly from persisted evaluations, test executions, and
            human reviews.
          </p>
        </div>
        <div className="flex items-center gap-2">
          <Badge variant="info">{summary.totalEvaluations} evaluations</Badge>
          <Badge variant="success">{summary.completedReviews} reviews</Badge>
        </div>
      </div>

      {smallSample && (
        <div className="flex items-start gap-2.5 rounded-lg border border-amber-500/30 bg-amber-500/10 p-3.5 text-xs text-amber-200">
          <Info className="h-4 w-4 text-amber-400 shrink-0 mt-0.5" />
          <p>
            Small sample size ({summary.completedReviews} completed review
            {summary.completedReviews === 1 ? '' : 's'}). Treat win rates and score distributions
            as directional rather than statistically conclusive.
          </p>
        </div>
      )}

      {/* Key rate cards */}
      <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
        <Card>
          <CardContent className="pt-5">
            <p className="text-xs text-textMuted">Compilation Success Rate</p>
            <p className="mt-1 text-2xl font-semibold text-textPrimary">
              {summary.totalModelResponses > 0 ? formatPercent(summary.compilationRate) : 'N/A'}
            </p>
            <p className="mt-0.5 text-[11px] text-textMuted">
              {summary.successfulCompilations} of {summary.totalModelResponses} responses compiled
            </p>
          </CardContent>
        </Card>
        <Card>
          <CardContent className="pt-5">
            <p className="text-xs text-textMuted">Test Correctness Rate</p>
            <p className="mt-1 text-2xl font-semibold text-emerald-400">
              {summary.verifiedResponses > 0 ? formatPercent(summary.testPassRate) : 'N/A'}
            </p>
            <p className="mt-0.5 text-[11px] text-textMuted">
              {summary.passedResponses} of {summary.verifiedResponses} test-verified runs
            </p>
          </CardContent>
        </Card>
        <Card>
          <CardContent className="pt-5">
            <p className="text-xs text-textMuted">Average Execution Time</p>
            <p className="mt-1 text-2xl font-semibold text-textPrimary">
              {summary.avgExecutionTimeMs !== null ? formatDuration(summary.avgExecutionTimeMs) : 'N/A'}
            </p>
            <p className="mt-0.5 text-[11px] text-textMuted">Across compiled executions</p>
          </CardContent>
        </Card>
        <Card>
          <CardContent className="pt-5">
            <p className="text-xs text-textMuted">Exportable Dataset Rows</p>
            <p className="mt-1 text-2xl font-semibold text-violet-400">
              {summary.availableDatasetRecords}
            </p>
            <p className="mt-0.5 text-[11px] text-textMuted">Decisive (non-tie) reviewed pairs</p>
          </CardContent>
        </Card>
      </div>

      {/* Charts grid */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <Card>
          <CardHeader>
            <CardTitle>Preference Distribution</CardTitle>
            <CardDescription>Share of human reviews selecting A, B, or Tie</CardDescription>
          </CardHeader>
          <CardContent className="h-72">
            {summary.completedReviews === 0 ? (
              <div className="h-full flex items-center justify-center text-xs text-textMuted">
                No completed reviews yet.
              </div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie
                    data={data.preferenceDistribution.filter((d) => d.count > 0)}
                    dataKey="count"
                    nameKey="label"
                    cx="50%"
                    cy="50%"
                    outerRadius={88}
                    label
                    isAnimationActive={false}
                  >
                    {data.preferenceDistribution
                      .filter((d) => d.count > 0)
                      .map((entry) => {
                        const colorIdx = entry.label === 'Solution A' ? 0 : entry.label === 'Solution B' ? 1 : 2;
                        return <Cell key={entry.label} fill={PIE_COLORS[colorIdx]} />;
                      })}
                  </Pie>
                  <Tooltip contentStyle={tooltipStyle} />
                  <Legend />
                </PieChart>
              </ResponsiveContainer>
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Failure Categories</CardTitle>
            <CardDescription>Breakdown of non-passing model responses</CardDescription>
          </CardHeader>
          <CardContent className="h-72">
            {data.failureCategories.length === 0 ? (
              <div className="h-full flex items-center justify-center text-xs text-textMuted">
                No failures recorded yet.
              </div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={data.failureCategories}>
                  <CartesianGrid strokeDasharray="3 3" stroke="rgba(148,163,184,0.15)" />
                  <XAxis dataKey="category" stroke="#7888a1" fontSize={10} />
                  <YAxis stroke="#7888a1" fontSize={11} allowDecimals={false} />
                  <Tooltip contentStyle={tooltipStyle} />
                  <Bar dataKey="count" name="Responses" fill="#ef4444" radius={[4, 4, 0, 0]} maxBarSize={56} isAnimationActive={false} />
                </BarChart>
              </ResponsiveContainer>
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Review Score Distribution (1–5)</CardTitle>
            <CardDescription>Rubric scores across all submitted human reviews</CardDescription>
          </CardHeader>
          <CardContent className="h-72">
            {summary.completedReviews === 0 ? (
              <div className="h-full flex items-center justify-center text-xs text-textMuted">
                No review scores yet.
              </div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={data.scoreDistribution}>
                  <CartesianGrid strokeDasharray="3 3" stroke="rgba(148,163,184,0.15)" />
                  <XAxis dataKey="score" stroke="#7888a1" fontSize={11} />
                  <YAxis stroke="#7888a1" fontSize={11} allowDecimals={false} />
                  <Tooltip contentStyle={tooltipStyle} />
                  <Legend />
                  <Bar dataKey="readability" name="Readability" fill="#3b82f6" maxBarSize={24} isAnimationActive={false} />
                  <Bar dataKey="efficiency" name="Efficiency" fill="#10b981" maxBarSize={24} isAnimationActive={false} />
                  <Bar dataKey="correctness" name="Correctness" fill="#8b5cf6" maxBarSize={24} isAnimationActive={false} />
                  <Bar dataKey="maintainability" name="Maintainability" fill="#f59e0b" maxBarSize={24} isAnimationActive={false} />
                </BarChart>
              </ResponsiveContainer>
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Dataset Growth</CardTitle>
            <CardDescription>Cumulative decisive preference records over time</CardDescription>
          </CardHeader>
          <CardContent className="h-72">
            {data.datasetGrowth.length === 0 ? (
              <div className="h-full flex items-center justify-center text-xs text-textMuted">
                No dataset records yet.
              </div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <LineChart data={data.datasetGrowth}>
                  <CartesianGrid strokeDasharray="3 3" stroke="rgba(148,163,184,0.15)" />
                  <XAxis dataKey="date" stroke="#7888a1" fontSize={11} />
                  <YAxis stroke="#7888a1" fontSize={11} allowDecimals={false} />
                  <Tooltip contentStyle={tooltipStyle} />
                  <Line
                    type="monotone"
                    dataKey="cumulativeRecords"
                    name="Cumulative Records"
                    stroke="#8b5cf6"
                    strokeWidth={2}
                    isAnimationActive={false}
                  />
                </LineChart>
              </ResponsiveContainer>
            )}
          </CardContent>
        </Card>
      </div>

      {/* Model table */}
      <Card>
        <CardHeader>
          <CardTitle>Per-Model Statistics</CardTitle>
          <CardDescription>Execution, compilation, latency, and preference breakdown</CardDescription>
        </CardHeader>
        <CardContent className="p-0">
          {summary.modelComparison.length === 0 ? (
            <div className="py-10 text-center text-xs text-textMuted">
              No model responses recorded yet.
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-borderSubtle bg-surfaceElevated/40 text-[11px] uppercase tracking-wider text-textMuted">
                  <tr>
                    <th className="px-5 py-3">Model</th>
                    <th className="px-4 py-3">Runs</th>
                    <th className="px-4 py-3">Compile %</th>
                    <th className="px-4 py-3">Test Pass %</th>
                    <th className="px-4 py-3">W / L / T</th>
                    <th className="px-4 py-3">Win %</th>
                    <th className="px-4 py-3">Avg Exec</th>
                    <th className="px-4 py-3">Avg Gen Latency</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-borderSubtle/60">
                  {summary.modelComparison.map((m) => (
                    <tr key={m.modelName}>
                      <td className="px-5 py-3 font-mono font-medium text-textPrimary">
                        {m.modelName}
                      </td>
                      <td className="px-4 py-3">{m.totalResponses}</td>
                      <td className="px-4 py-3">{formatPercent(m.compileRate)}</td>
                      <td className="px-4 py-3">
                        {m.verifiedCount > 0 ? formatPercent(m.passRate) : 'Unverified'}
                      </td>
                      <td className="px-4 py-3 font-mono">
                        {m.wins} / {m.losses} / {m.ties}
                      </td>
                      <td className="px-4 py-3 text-emerald-400">
                        {m.wins + m.losses > 0 ? formatPercent(m.winRate) : 'N/A'}
                      </td>
                      <td className="px-4 py-3">{formatDuration(m.avgExecutionTimeMs)}</td>
                      <td className="px-4 py-3">{formatDuration(m.avgGenerationLatencyMs)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </CardContent>
      </Card>

      {/* Metric definitions */}
      <Card>
        <CardHeader>
          <CardTitle>Metric Definitions</CardTitle>
          <CardDescription>Exact formulas used to compute every metric on this page</CardDescription>
        </CardHeader>
        <CardContent className="grid grid-cols-1 md:grid-cols-2 gap-4 text-xs">
          {Object.entries(data.metricDefinitions).map(([name, definition]) => (
            <div
              key={name}
              className="rounded-md border border-borderSubtle bg-bg/50 p-3 space-y-1"
            >
              <p className="font-semibold text-textPrimary">{name}</p>
              <p className="text-textMuted leading-relaxed">{definition}</p>
            </div>
          ))}
        </CardContent>
      </Card>
    </div>
  );
}
