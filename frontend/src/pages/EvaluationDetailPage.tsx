import React, { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  ArrowLeft,
  ArrowRight,
  CheckCircle2,
  Columns2,
  GitCompare,
  Loader2,
  RotateCcw,
  StopCircle,
  Trash2,
} from 'lucide-react';
import { api, ApiError } from '@/lib/api';
import { useAuth } from '@/context/AuthContext';
import type { EvalTaskResponse, PreferredVariant } from '@/lib/types';
import { cn, formatDateTime, isActiveStatus } from '@/lib/utils';
import { CodePanel } from '@/components/code/CodePanel';
import { CodeDiffViewer } from '@/components/code/CodeDiffViewer';
import { Button } from '@/components/ui/Button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/Card';
import { Badge, TaskStatusBadge } from '@/components/ui/Badge';
import { Label, Textarea } from '@/components/ui/Input';
import { ConfirmDialog, Skeleton } from '@/components/ui/Dialog';
import { useToast } from '@/components/ui/Toast';

const LIFECYCLE_STEPS = ['PENDING', 'GENERATING', 'COMPILING', 'EXECUTING', 'EVALUATED'] as const;

function ScoreSelector({
  id,
  label,
  value,
  onChange,
  disabled,
}: {
  id: string;
  label: string;
  value: number;
  onChange: (val: number) => void;
  disabled?: boolean;
}) {
  return (
    <div className="space-y-1.5">
      <div className="flex items-center justify-between">
        <Label htmlFor={id}>{label}</Label>
        <span className="font-mono text-xs font-semibold text-accent">{value} / 5</span>
      </div>
      <div className="flex items-center gap-1" role="radiogroup" aria-label={label}>
        {[1, 2, 3, 4, 5].map((score) => (
          <button
            key={score}
            id={score === 1 ? id : undefined}
            type="button"
            disabled={disabled}
            onClick={() => onChange(score)}
            aria-checked={value === score}
            role="radio"
            className={cn(
              'h-8 flex-1 rounded-md border text-xs font-medium transition-colors',
              value === score
                ? 'border-accent bg-accent text-white'
                : 'border-borderSubtle bg-bg text-textSecondary hover:bg-surfaceElevated',
              disabled && 'opacity-50 pointer-events-none'
            )}
          >
            {score}
          </button>
        ))}
      </div>
    </div>
  );
}

export function ReviewPanel({
  task,
  onSubmitted,
  showNextButton = true,
}: {
  task: EvalTaskResponse;
  onSubmitted?: () => void;
  showNextButton?: boolean;
}) {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const toast = useToast();

  const [preferred, setPreferred] = useState<PreferredVariant | ''>(
    task.review?.preferredVariant ?? ''
  );
  const [readability, setReadability] = useState(task.review?.readabilityScore ?? 4);
  const [efficiency, setEfficiency] = useState(task.review?.efficiencyScore ?? 4);
  const [correctness, setCorrectness] = useState(task.review?.correctnessScore ?? 4);
  const [maintainability, setMaintainability] = useState(task.review?.maintainabilityScore ?? 4);
  const [rationale, setRationale] = useState(task.review?.rationale ?? '');
  const [error, setError] = useState<string | null>(null);

  const reviewMutation = useMutation({
    mutationFn: () =>
      api.submitReview(task.id, {
        preferredVariant: preferred as PreferredVariant,
        readabilityScore: readability,
        efficiencyScore: efficiency,
        correctnessScore: correctness,
        maintainabilityScore: maintainability,
        rationale: rationale.trim(),
        presentedBlind: Boolean(task.blindActive),
      }),
    onSuccess: () => {
      toast.success('Review submitted', 'Preference record saved for dataset export.');
      void queryClient.invalidateQueries({ queryKey: ['eval', task.id] });
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] });
      void queryClient.invalidateQueries({ queryKey: ['evals'] });
      void queryClient.invalidateQueries({ queryKey: ['analytics'] });
      void queryClient.invalidateQueries({ queryKey: ['dataset-preview'] });
      onSubmitted?.();
    },
    onError: (err) => {
      setError(err instanceof ApiError ? err.message : 'Failed to submit review.');
    },
  });

  const handleNextPending = async () => {
    try {
      const next = await api.nextPendingReview(task.id);
      if (next) {
        navigate(`/evals/${next.id}`);
      } else {
        toast.info('Queue complete', 'No more evaluations are waiting for review.');
      }
    } catch {
      toast.error('Could not load next pending review');
    }
  };

  if (task.review) {
    return (
      <Card>
        <CardHeader className="flex-row items-center justify-between gap-2">
          <div>
            <CardTitle className="flex items-center gap-2">
              <CheckCircle2 className="h-4 w-4 text-emerald-400" />
              Completed Human Review
            </CardTitle>
            <CardDescription>
              Submitted by {task.review.reviewerUsername ?? 'reviewer'} on{' '}
              {formatDateTime(task.review.reviewedAt)}
            </CardDescription>
          </div>
          <Badge variant="success">
            Preferred: {task.review.preferredVariant === 'TIE' ? 'Tie' : `Solution ${task.review.preferredVariant}`}
          </Badge>
        </CardHeader>
        <CardContent className="space-y-4">
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-xs">
            {[
              ['Readability', task.review.readabilityScore],
              ['Efficiency', task.review.efficiencyScore],
              ['Correctness', task.review.correctnessScore],
              ['Maintainability', task.review.maintainabilityScore],
            ].map(([label, score]) => (
              <div
                key={String(label)}
                className="rounded-md border border-borderSubtle bg-bg/60 p-3 text-center"
              >
                <p className="text-textMuted">{label}</p>
                <p className="mt-1 text-lg font-semibold text-textPrimary">{score} / 5</p>
              </div>
            ))}
          </div>
          <div>
            <p className="text-xs font-medium text-textMuted">Rationale</p>
            <p className="mt-1 rounded-md border border-borderSubtle bg-bg/60 p-3 text-sm text-textSecondary whitespace-pre-wrap">
              {task.review.rationale}
            </p>
          </div>
          {showNextButton && (
            <div className="flex justify-end">
              <Button variant="outline" size="sm" onClick={() => void handleNextPending()}>
                Next Pending Review
                <ArrowRight className="h-3.5 w-3.5" />
              </Button>
            </div>
          )}
        </CardContent>
      </Card>
    );
  }

  if (task.status !== 'EVALUATED') {
    return null;
  }

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    if (!preferred) {
      setError('Select Solution A, Solution B, or Tie before submitting.');
      return;
    }
    if (!rationale.trim()) {
      setError('Please provide a written rationale explaining your preference.');
      return;
    }
    reviewMutation.mutate();
  };

  return (
    <Card>
      <CardHeader>
        <CardTitle>Human Preference Review</CardTitle>
        <CardDescription>
          Compare correctness, readability, efficiency, and maintainability. Decisive choices (A
          or B) become eligible for SFT and DPO JSONL exports.
        </CardDescription>
      </CardHeader>
      <CardContent>
        <form onSubmit={handleSubmit} className="space-y-5" noValidate>
          {error && (
            <div
              role="alert"
              className="rounded-md border border-red-500/40 bg-red-500/10 px-3 py-2 text-xs text-red-400"
            >
              {error}
            </div>
          )}

          <div className="space-y-2">
            <Label>Preferred Solution</Label>
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3" role="radiogroup" aria-label="Preferred solution">
              {(['A', 'B', 'TIE', 'ABSTAIN'] as const).map((choice) => (
                <button
                  key={choice}
                  type="button"
                  role="radio"
                  aria-checked={preferred === choice}
                  onClick={() => setPreferred(choice)}
                  className={cn(
                    'rounded-md border px-4 py-3 text-sm font-medium transition-colors',
                    preferred === choice
                      ? choice === 'A'
                        ? 'border-blue-500 bg-blue-500/15 text-blue-300'
                        : choice === 'B'
                          ? 'border-violet-500 bg-violet-500/15 text-violet-300'
                          : choice === 'TIE'
                            ? 'border-amber-500 bg-amber-500/15 text-amber-300'
                            : 'border-slate-500 bg-slate-500/15 text-slate-300'
                      : 'border-borderSubtle bg-bg text-textSecondary hover:bg-surfaceElevated'
                  )}
                >
                  {choice === 'TIE' ? 'Tie' : choice === 'ABSTAIN' ? 'Abstain' : `Prefer Solution ${choice}`}
                </button>
              ))}
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
            <ScoreSelector
              id="score-readability"
              label="Readability"
              value={readability}
              onChange={setReadability}
              disabled={reviewMutation.isPending}
            />
            <ScoreSelector
              id="score-efficiency"
              label="Efficiency"
              value={efficiency}
              onChange={setEfficiency}
              disabled={reviewMutation.isPending}
            />
            <ScoreSelector
              id="score-correctness"
              label="Correctness"
              value={correctness}
              onChange={setCorrectness}
              disabled={reviewMutation.isPending}
            />
            <ScoreSelector
              id="score-maintainability"
              label="Maintainability"
              value={maintainability}
              onChange={setMaintainability}
              disabled={reviewMutation.isPending}
            />
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="review-rationale">Written Rationale</Label>
            <Textarea
              id="review-rationale"
              rows={3}
              value={rationale}
              onChange={(e) => setRationale(e.target.value)}
              placeholder="Explain why the preferred solution is better (time complexity, edge-case handling, clarity, idiomatic Java)..."
              disabled={reviewMutation.isPending}
              required
            />
          </div>

          <div className="flex flex-wrap items-center justify-between gap-3">
            {showNextButton ? (
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => void handleNextPending()}
              >
                Skip to Next Pending
                <ArrowRight className="h-3.5 w-3.5" />
              </Button>
            ) : (
              <div />
            )}
            <Button type="submit" disabled={reviewMutation.isPending}>
              {reviewMutation.isPending && <Loader2 className="h-4 w-4 animate-spin" />}
              Submit Review
            </Button>
          </div>
        </form>
      </CardContent>
    </Card>
  );
}

export function EvaluationDetailPage() {
  const { id } = useParams();
  const { user } = useAuth();
  const taskId = Number(id);
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const toast = useToast();

  const [viewMode, setViewMode] = useState<'side-by-side' | 'diff'>('side-by-side');
  const [deleteOpen, setDeleteOpen] = useState(false);

  const { data: task, isLoading, isError, error } = useQuery({
    queryKey: ['eval', taskId],
    queryFn: ({ signal }) => api.getEval(taskId, signal),
    enabled: Number.isFinite(taskId),
    refetchInterval: (query) => {
      const current = query.state.data;
      return current && isActiveStatus(current.status) ? 1500 : false;
    },
  });

  const cancelMutation = useMutation({
    mutationFn: () => api.cancelEval(taskId),
    onSuccess: () => {
      toast.info('Cancellation requested');
      void queryClient.invalidateQueries({ queryKey: ['eval', taskId] });
    },
    onError: (err) => toast.error('Cancel failed', err instanceof Error ? err.message : undefined),
  });

  const retryMutation = useMutation({
    mutationFn: (variant?: 'A' | 'B') => api.retryEval(taskId, variant),
    onSuccess: () => {
      toast.success('Evaluation re-queued');
      void queryClient.invalidateQueries({ queryKey: ['eval', taskId] });
    },
    onError: (err) => toast.error('Retry failed', err instanceof Error ? err.message : undefined),
  });

  const aiJudgeMutation = useMutation({
    mutationFn: () => api.triggerAiReview(taskId),
    onSuccess: () => {
      toast.success('AI review recorded', 'Stored separately from deterministic tests and human reviews.');
      void queryClient.invalidateQueries({ queryKey: ['ai-reviews', taskId] });
    },
    onError: (err) => toast.error('AI review failed', err instanceof Error ? err.message : undefined),
  });

  const { data: aiReviews = [] } = useQuery({
    queryKey: ['ai-reviews', taskId],
    queryFn: ({ signal }) => api.getAiReviews(taskId, signal),
    enabled: Number.isFinite(taskId) && !isLoading,
  });

  const deleteMutation = useMutation({
    mutationFn: () => api.deleteEval(taskId),
    onSuccess: () => {
      toast.success('Evaluation deleted');
      void queryClient.invalidateQueries({ queryKey: ['evals'] });
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] });
      void queryClient.invalidateQueries({ queryKey: ['analytics'] });
      void queryClient.invalidateQueries({ queryKey: ['next-pending-review'] });
      navigate('/history');
    },
    onError: (err) => toast.error('Delete failed', err instanceof Error ? err.message : undefined),
  });

  if (isLoading) {
    return (
      <div className="space-y-6">
        <Skeleton className="h-16" />
        <div className="grid grid-cols-1 xl:grid-cols-2 gap-4">
          <Skeleton className="h-[440px]" />
          <Skeleton className="h-[440px]" />
        </div>
      </div>
    );
  }

  if (isError || !task) {
    return (
      <Card>
        <CardContent className="py-12 text-center space-y-3">
          <AlertTriangle className="h-8 w-8 text-red-400 mx-auto" />
          <p className="text-sm font-medium text-textPrimary">
            {error instanceof ApiError ? error.message : 'Evaluation not found.'}
          </p>
          <Link to="/history">
            <Button variant="outline" size="sm">
              Back to History
            </Button>
          </Link>
        </CardContent>
      </Card>
    );
  }

  const canModify = user?.role === 'ADMIN' || task.ownerUsername === user?.username;
  const variantA = task.modelResponses.find((r) => r.variantLabel === 'A');
  const variantB = task.modelResponses.find((r) => r.variantLabel === 'B');
  const active = isActiveStatus(task.status);
  const currentStepIdx = LIFECYCLE_STEPS.indexOf(
    task.status === 'REVIEWED' ? 'EVALUATED' : (task.status as (typeof LIFECYCLE_STEPS)[number])
  );

  return (
    <div className="space-y-6">
      {/* Top breadcrumb + actions */}
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="space-y-1.5 min-w-0">
          <Link
            to="/history"
            className="inline-flex items-center gap-1 text-xs text-textMuted hover:text-textPrimary"
          >
            <ArrowLeft className="h-3.5 w-3.5" />
            Back to Evaluation History
          </Link>
          <div className="flex flex-wrap items-center gap-2.5">
            <h1 className="text-xl font-semibold tracking-tight text-textPrimary">
              #{task.id} · {task.className}
            </h1>
            <TaskStatusBadge status={task.status} />
            <Badge variant={task.executionMode === 'DEMO' ? 'warning' : 'success'}>
              {task.executionMode === 'DEMO' ? 'Demo Fixtures' : task.executionMode}
            </Badge>
          </div>
          <p className="text-sm text-textSecondary max-w-4xl whitespace-pre-wrap">{task.prompt}</p>
        </div>

        <div className="flex flex-wrap items-center gap-2 shrink-0">
          {variantA && variantB && (
            <div className="inline-flex rounded-md border border-borderSubtle bg-surface p-0.5">
              <button
                type="button"
                onClick={() => setViewMode('side-by-side')}
                className={cn(
                  'inline-flex items-center gap-1.5 rounded px-2.5 py-1 text-xs font-medium',
                  viewMode === 'side-by-side'
                    ? 'bg-accent text-white'
                    : 'text-textSecondary hover:text-textPrimary'
                )}
              >
                <Columns2 className="h-3.5 w-3.5" />
                Side-by-Side
              </button>
              <button
                type="button"
                onClick={() => setViewMode('diff')}
                className={cn(
                  'inline-flex items-center gap-1.5 rounded px-2.5 py-1 text-xs font-medium',
                  viewMode === 'diff'
                    ? 'bg-accent text-white'
                    : 'text-textSecondary hover:text-textPrimary'
                )}
              >
                <GitCompare className="h-3.5 w-3.5" />
                Diff
              </button>
            </div>
          )}

          {active && canModify && (
            <Button
              variant="outline"
              size="sm"
              onClick={() => cancelMutation.mutate()}
              disabled={cancelMutation.isPending}
            >
              <StopCircle className="h-3.5 w-3.5" />
              Cancel
            </Button>
          )}
          {(task.status === 'FAILED' || task.status === 'CANCELLED' || task.status === 'PARTIAL') && canModify && (
            <>
              {task.status === 'PARTIAL' && !variantA && (
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => retryMutation.mutate('A')}
                  disabled={retryMutation.isPending}
                >
                  <RotateCcw className="h-3.5 w-3.5" />
                  Retry A Only
                </Button>
              )}
              {task.status === 'PARTIAL' && !variantB && (
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => retryMutation.mutate('B')}
                  disabled={retryMutation.isPending}
                >
                  <RotateCcw className="h-3.5 w-3.5" />
                  Retry B Only
                </Button>
              )}
              <Button
                variant="outline"
                size="sm"
                onClick={() => retryMutation.mutate(undefined)}
                disabled={retryMutation.isPending}
              >
                <RotateCcw className="h-3.5 w-3.5" />
                Re-run Both
              </Button>
            </>
          )}
          {!task.blindActive && task.executionMode !== 'DEMO' && variantA && variantB && (
            <Button
              variant="outline"
              size="sm"
              onClick={() => aiJudgeMutation.mutate()}
              disabled={aiJudgeMutation.isPending}
            >
              {aiJudgeMutation.isPending && <Loader2 className="h-3.5 w-3.5 animate-spin" />}
              Run AI Reviewer
            </Button>
          )}
          {canModify && (
            <Button
              variant="ghost"
              size="sm"
              onClick={() => setDeleteOpen(true)}
              className="text-red-400 hover:bg-red-500/10 hover:text-red-300"
            >
              <Trash2 className="h-3.5 w-3.5" />
              Delete
            </Button>
          )}
        </div>
      </div>

      {/* Live lifecycle progress */}
      {active && (
        <Card>
          <CardContent className="py-5 space-y-3">
            <div className="flex items-center gap-2 text-sm font-medium text-textPrimary">
              <Loader2 className="h-4 w-4 animate-spin text-accent" />
              Evaluation in progress — current stage: {task.status}
            </div>
            <div className="grid grid-cols-2 sm:grid-cols-5 gap-2">
              {LIFECYCLE_STEPS.map((step, idx) => (
                <div
                  key={step}
                  className={cn(
                    'rounded-md border px-2 py-1.5 text-center text-[11px] font-medium',
                    idx < currentStepIdx
                      ? 'border-emerald-500/40 bg-emerald-500/10 text-emerald-400'
                      : idx === currentStepIdx
                        ? 'border-accent bg-accent/15 text-accent'
                        : 'border-borderSubtle bg-bg text-textMuted'
                  )}
                >
                  {step}
                </div>
              ))}
            </div>
          </CardContent>
        </Card>
      )}

      {/* Failure message */}
      {task.status === 'FAILED' && task.failureMessage && (
        <div
          role="alert"
          className="rounded-lg border border-red-500/40 bg-red-500/10 p-4 text-xs text-red-300 flex items-start gap-3"
        >
          <AlertTriangle className="h-4 w-4 text-red-400 shrink-0 mt-0.5" />
          <div>
            <p className="font-semibold">Evaluation Failed</p>
            <p className="mt-0.5 font-mono whitespace-pre-wrap">{task.failureMessage}</p>
          </div>
        </div>
      )}

      {/* Demo / Blind / Duplicate disclosures */}
      {task.executionMode === 'DEMO' && variantA && (
        <div className="rounded-md border border-amber-500/25 bg-amber-500/5 px-3.5 py-2 text-[11px] text-amber-300">
          Offline demonstration output — generated deterministically from curated Java templates,
          not from a live AI model.
        </div>
      )}
      {task.blindActive && (
        <div className="rounded-md border border-blue-500/30 bg-blue-500/10 px-3.5 py-2 text-xs text-blue-700 dark:text-blue-200">
          Blind review active: presentation order is randomized server-side. Model name, strategy,
          provider, sampling temperature, and AI judge preference are hidden until you submit your vote.
        </div>
      )}
      {task.duplicateDetected && (
        <div className="rounded-md border border-amber-500/30 bg-amber-500/10 px-3.5 py-2 text-xs text-amber-800 dark:text-amber-200">
          Duplicate outputs detected: Variant A and Variant B have identical normalized source code.
          Strict DPO preference exports exclude duplicates by default.
        </div>
      )}
      {task.status === 'PARTIAL' && task.failureMessage && (
        <div className="rounded-md border border-amber-500/35 bg-amber-500/10 px-3.5 py-2.5 text-xs text-amber-800 dark:text-amber-200">
          {task.failureMessage}
        </div>
      )}

      {/* Flagship Code Comparison */}
      {variantA && variantB ? (
        viewMode === 'side-by-side' ? (
          <div className="grid grid-cols-1 xl:grid-cols-2 gap-4">
            <CodePanel key={variantA.id} response={variantA} />
            <CodePanel key={variantB.id} response={variantB} />
          </div>
        ) : (
          <CodeDiffViewer
            codeA={variantA.generatedCode}
            codeB={variantB.generatedCode}
            labelA={`Solution A (${variantA.modelName})`}
            labelB={`Solution B (${variantB.modelName})`}
          />
        )
      ) : variantA || variantB ? (
        <div className="grid grid-cols-1 xl:grid-cols-2 gap-4">
          {variantA ? (
            <CodePanel key={variantA.id} response={variantA} />
          ) : (
            <Card>
              <CardContent className="py-16 text-center text-sm text-textMuted flex flex-col items-center gap-2">
                {active && <Loader2 className="h-5 w-5 animate-spin text-accent" />}
                {active ? 'Generating & evaluating Candidate A...' : 'Candidate A failed or is awaiting retry.'}
              </CardContent>
            </Card>
          )}
          {variantB ? (
            <CodePanel key={variantB.id} response={variantB} />
          ) : (
            <Card>
              <CardContent className="py-16 text-center text-sm text-textMuted flex flex-col items-center gap-2">
                {active && <Loader2 className="h-5 w-5 animate-spin text-accent" />}
                {active ? 'Generating & evaluating Candidate B...' : 'Candidate B failed or is awaiting retry.'}
              </CardContent>
            </Card>
          )}
        </div>
      ) : !active ? (
        <Card>
          <CardContent className="py-10 text-center text-sm text-textMuted">
            No generated solutions are available for this evaluation yet.
          </CardContent>
        </Card>
      ) : null}

      {/* Metadata strip */}
      <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-xs">
        <div className="rounded-md border border-borderSubtle bg-surface px-3.5 py-2.5">
          <p className="text-textMuted">Created</p>
          <p className="mt-0.5 text-textPrimary">{formatDateTime(task.createdAt)}</p>
        </div>
        <div className="rounded-md border border-borderSubtle bg-surface px-3.5 py-2.5">
          <p className="text-textMuted">Completed</p>
          <p className="mt-0.5 text-textPrimary">{formatDateTime(task.completedAt)}</p>
        </div>
        <div className="rounded-md border border-borderSubtle bg-surface px-3.5 py-2.5">
          <p className="text-textMuted">Test Cases</p>
          <p className="mt-0.5 text-textPrimary">
            {task.testCases.length > 0 ? `${task.testCases.length} configured` : 'None (unverified)'}
          </p>
        </div>
        <div className="rounded-md border border-borderSubtle bg-surface px-3.5 py-2.5">
          <p className="text-textMuted">Attempts</p>
          <p className="mt-0.5 text-textPrimary">{task.attemptCount}</p>
        </div>
      </div>

      {/* Integrated Human Review */}
      <ReviewPanel key={task.id} task={task} />

      {/* Optional AI Reviewer (hidden while blind review is active) */}
      {!task.blindActive && aiReviews.length > 0 && (
        <Card>
          <CardHeader>
            <CardTitle>AI Reviewer Assessment (Advisory Only)</CardTitle>
            <CardDescription>
              Kept strictly separate from deterministic test verdicts and human preference reviews.
            </CardDescription>
          </CardHeader>
          <CardContent className="space-y-3 text-xs">
            {(aiReviews as Array<Record<string, unknown>>).map((r, idx) => (
              <div key={String(r.id ?? idx)} className="rounded-md border border-borderSubtle bg-bg/50 p-3 space-y-2">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <Badge variant="violet">Judge: {String(r.judgeModel ?? '')}</Badge>
                    <Badge variant="info">Preference: {String(r.preferredVariant ?? '')}</Badge>
                    <Badge variant="default">Uncertainty: {String(r.uncertainty ?? 'unknown')}</Badge>
                  </div>
                  {Boolean(r.selfEvaluationWarning) && (
                    <Badge variant="warning">Self-Evaluation Risk (same model)</Badge>
                  )}
                </div>
                <pre className="whitespace-pre-wrap break-words font-mono text-[11px] text-textSecondary">
                  {String(r.summaryJson ?? '')}
                </pre>
              </div>
            ))}
          </CardContent>
        </Card>
      )}

      <ConfirmDialog
        open={deleteOpen}
        title="Delete evaluation?"
        description={`This will permanently remove evaluation #${task.id} (${task.className}), its model outputs, test results, and any submitted review.`}
        confirmLabel="Delete"
        danger
        loading={deleteMutation.isPending}
        onConfirm={() => deleteMutation.mutate()}
        onCancel={() => setDeleteOpen(false)}
      />
    </div>
  );
}
