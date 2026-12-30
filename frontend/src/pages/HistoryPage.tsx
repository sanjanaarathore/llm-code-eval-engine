import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertCircle,
  ChevronLeft,
  ChevronRight,
  ExternalLink,
  RefreshCw,
  RotateCcw,
  Search,
  Trash2,
} from 'lucide-react';
import { api } from '@/lib/api';
import { useAuth } from '@/context/AuthContext';
import { formatDateTime } from '@/lib/utils';
import { Button } from '@/components/ui/Button';
import { Card, CardContent } from '@/components/ui/Card';
import { Input, Select } from '@/components/ui/Input';
import { Badge, TaskStatusBadge } from '@/components/ui/Badge';
import { ConfirmDialog, Skeleton } from '@/components/ui/Dialog';
import { useToast } from '@/components/ui/Toast';

export function HistoryPage() {
  const { user } = useAuth();
  const queryClient = useQueryClient();
  const toast = useToast();

  const [search, setSearch] = useState('');
  const [status, setStatus] = useState('all');
  const [reviewStatus, setReviewStatus] = useState<'all' | 'reviewed' | 'pending'>('all');
  const [mode, setMode] = useState('all');
  const [model, setModel] = useState('');
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [sort, setSort] = useState('createdAt,desc');
  const [page, setPage] = useState(0);
  const [deleteTargetId, setDeleteTargetId] = useState<number | null>(null);

  const { data, isLoading, isError, isFetching, refetch } = useQuery({
    queryKey: ['evals', { search, status, reviewStatus, mode, model, from, to, sort, page }],
    queryFn: ({ signal }) =>
      api.listEvals(
        {
          search: search.trim() || undefined,
          status: status === 'all' ? undefined : status,
          reviewStatus,
          mode: mode === 'all' ? undefined : mode,
          model: model.trim() || undefined,
          from: from || undefined,
          to: to || undefined,
          sort,
          page,
          size: 12,
        },
        signal
      ),
  });

  const deleteMutation = useMutation({
    mutationFn: (id: number) => api.deleteEval(id),
    onSuccess: () => {
      toast.success('Evaluation deleted');
      setDeleteTargetId(null);
      void queryClient.invalidateQueries({ queryKey: ['evals'] });
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] });
    },
    onError: (err) => toast.error('Delete failed', err instanceof Error ? err.message : undefined),
  });

  const retryMutation = useMutation({
    mutationFn: (id: number) => api.retryEval(id),
    onSuccess: () => {
      toast.success('Evaluation re-queued');
      void queryClient.invalidateQueries({ queryKey: ['evals'] });
    },
    onError: (err) => toast.error('Retry failed', err instanceof Error ? err.message : undefined),
  });

  const resetFilters = () => {
    setSearch('');
    setStatus('all');
    setReviewStatus('all');
    setMode('all');
    setModel('');
    setFrom('');
    setTo('');
    setPage(0);
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-xl font-semibold tracking-tight text-textPrimary">
            Evaluation History
          </h1>
          <p className="text-sm text-textMuted">
            Search, filter, sort, re-run, and manage your past evaluation tasks.
          </p>
        </div>
        <Link to="/evals/new">
          <Button size="sm">New Evaluation</Button>
        </Link>
      </div>

      {/* Filters */}
      <Card>
        <CardContent className="pt-5 space-y-3">
          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-3">
            <div className="relative lg:col-span-2">
              <Search className="h-4 w-4 text-textMuted absolute left-3 top-1/2 -translate-y-1/2" />
              <Input
                aria-label="Search evaluations"
                value={search}
                onChange={(e) => {
                  setSearch(e.target.value);
                  setPage(0);
                }}
                placeholder="Search prompt or class name..."
                className="pl-9"
              />
            </div>
            <Select
              aria-label="Filter by status"
              value={status}
              onChange={(e) => {
                setStatus(e.target.value);
                setPage(0);
              }}
            >
              <option value="all">All Statuses</option>
              <option value="PENDING">Pending</option>
              <option value="GENERATING">Generating</option>
              <option value="COMPILING">Compiling</option>
              <option value="EXECUTING">Executing</option>
              <option value="EVALUATED">Evaluated</option>
              <option value="REVIEWED">Reviewed</option>
              <option value="FAILED">Failed</option>
              <option value="CANCELLED">Cancelled</option>
            </Select>
            <Select
              aria-label="Filter by review status"
              value={reviewStatus}
              onChange={(e) => {
                setReviewStatus(e.target.value as 'all' | 'reviewed' | 'pending');
                setPage(0);
              }}
            >
              <option value="all">All Reviews</option>
              <option value="pending">Awaiting Review</option>
              <option value="reviewed">Reviewed</option>
            </Select>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3">
            <Select
              aria-label="Filter by mode"
              value={mode}
              onChange={(e) => {
                setMode(e.target.value);
                setPage(0);
              }}
            >
              <option value="all">All Modes</option>
              <option value="DEMO">Demo</option>
              <option value="LIVE">Live LLM</option>
              <option value="OLLAMA">Ollama</option>
            </Select>
            <Input
              aria-label="Filter by model name"
              value={model}
              onChange={(e) => {
                setModel(e.target.value);
                setPage(0);
              }}
              placeholder="Model name..."
            />
            <Input
              type="date"
              aria-label="Created from date"
              value={from}
              onChange={(e) => {
                setFrom(e.target.value);
                setPage(0);
              }}
            />
            <Input
              type="date"
              aria-label="Created to date"
              value={to}
              onChange={(e) => {
                setTo(e.target.value);
                setPage(0);
              }}
            />
            <Select
              aria-label="Sort order"
              value={sort}
              onChange={(e) => setSort(e.target.value)}
            >
              <option value="createdAt,desc">Newest first</option>
              <option value="createdAt,asc">Oldest first</option>
              <option value="className,asc">Class name A–Z</option>
              <option value="status,asc">Status</option>
            </Select>
          </div>

          <div className="flex items-center justify-between text-xs text-textMuted">
            <span>
              {data ? `${data.totalElements} evaluation${data.totalElements === 1 ? '' : 's'}` : ''}
              {isFetching ? ' · Updating...' : ''}
            </span>
            <button onClick={resetFilters} className="text-accent hover:underline">
              Clear filters
            </button>
          </div>
        </CardContent>
      </Card>

      {/* Table */}
      <Card>
        <CardContent className="p-0">
          {isLoading ? (
            <div className="p-5 space-y-2">
              {Array.from({ length: 5 }).map((_, i) => (
                <Skeleton key={i} className="h-12" />
              ))}
            </div>
          ) : isError ? (
            <div className="py-14 text-center space-y-3">
              <AlertCircle className="h-7 w-7 text-red-400 mx-auto" />
              <p className="text-sm text-textPrimary">Could not load evaluation history.</p>
              <Button variant="outline" size="sm" onClick={() => void refetch()}>
                <RefreshCw className="h-3.5 w-3.5" />
                Retry
              </Button>
            </div>
          ) : !data || data.items.length === 0 ? (
            <div className="py-16 text-center text-sm text-textMuted">
              No evaluations match your filters.
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-borderSubtle bg-surfaceElevated/40 text-[11px] uppercase tracking-wider text-textMuted">
                  <tr>
                    <th className="px-4 py-3">ID</th>
                    <th className="px-4 py-3">Class / Prompt</th>
                    <th className="px-4 py-3">Mode</th>
                    <th className="px-4 py-3">Status</th>
                    <th className="px-4 py-3">Models</th>
                    <th className="px-4 py-3">Review</th>
                    <th className="px-4 py-3">Created</th>
                    <th className="px-4 py-3 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-borderSubtle/60">
                  {data.items.map((task) => (
                    <tr key={task.id} className="hover:bg-surfaceElevated/35 transition-colors">
                      <td className="px-4 py-3 font-mono text-textMuted">#{task.id}</td>
                      <td className="px-4 py-3 max-w-xs">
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
                      <td className="px-4 py-3 font-mono text-[11px] text-textSecondary whitespace-nowrap">
                        {task.modelA} / {task.modelB}
                      </td>
                      <td className="px-4 py-3 text-textSecondary whitespace-nowrap">
                        {task.review ? `Prefer ${task.review.preferredVariant}` : '—'}
                      </td>
                      <td className="px-4 py-3 text-textMuted whitespace-nowrap">
                        {formatDateTime(task.createdAt)}
                      </td>
                      <td className="px-4 py-3">
                        <div className="flex items-center justify-end gap-1">
                          <Link
                            to={`/evals/${task.id}`}
                            aria-label={`View evaluation ${task.id}`}
                            className="inline-flex h-7 w-7 items-center justify-center rounded hover:bg-surfaceElevated text-textSecondary hover:text-textPrimary"
                          >
                            <ExternalLink className="h-3.5 w-3.5" />
                          </Link>
                          {(task.status === 'FAILED' || task.status === 'CANCELLED') &&
                            (user?.role === 'ADMIN' || task.ownerUsername === user?.username) && (
                            <button
                              type="button"
                              onClick={() => retryMutation.mutate(task.id)}
                              aria-label={`Re-run evaluation ${task.id}`}
                              className="inline-flex h-7 w-7 items-center justify-center rounded hover:bg-surfaceElevated text-textSecondary hover:text-accent"
                            >
                              <RotateCcw className="h-3.5 w-3.5" />
                            </button>
                          )}
                          {(user?.role === 'ADMIN' || task.ownerUsername === user?.username) && (
                            <button
                              type="button"
                              onClick={() => setDeleteTargetId(task.id)}
                              aria-label={`Delete evaluation ${task.id}`}
                              className="inline-flex h-7 w-7 items-center justify-center rounded hover:bg-red-500/10 text-textMuted hover:text-red-400"
                            >
                              <Trash2 className="h-3.5 w-3.5" />
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {/* Pagination */}
          {data && data.totalPages > 1 && (
            <div className="flex items-center justify-between border-t border-borderSubtle px-4 py-3 text-xs">
              <span className="text-textMuted">
                Page {data.page + 1} of {data.totalPages}
              </span>
              <div className="flex items-center gap-2">
                <Button
                  variant="outline"
                  size="sm"
                  disabled={page === 0}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                >
                  <ChevronLeft className="h-3.5 w-3.5" />
                  Previous
                </Button>
                <Button
                  variant="outline"
                  size="sm"
                  disabled={page + 1 >= data.totalPages}
                  onClick={() => setPage((p) => p + 1)}
                >
                  Next
                  <ChevronRight className="h-3.5 w-3.5" />
                </Button>
              </div>
            </div>
          )}
        </CardContent>
      </Card>

      <ConfirmDialog
        open={deleteTargetId !== null}
        title="Delete evaluation?"
        description={`Permanently delete evaluation #${deleteTargetId}? This cannot be undone.`}
        confirmLabel="Delete"
        danger
        loading={deleteMutation.isPending}
        onConfirm={() => deleteTargetId !== null && deleteMutation.mutate(deleteTargetId)}
        onCancel={() => setDeleteTargetId(null)}
      />
    </div>
  );
}
