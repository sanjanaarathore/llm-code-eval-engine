import { Link } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, CheckCircle2, RefreshCw } from 'lucide-react';
import { api } from '@/lib/api';
import { CodePanel } from '@/components/code/CodePanel';
import { ReviewPanel } from '@/pages/EvaluationDetailPage';
import { Button } from '@/components/ui/Button';
import { Card, CardContent } from '@/components/ui/Card';
import { Badge, TaskStatusBadge } from '@/components/ui/Badge';
import { Skeleton } from '@/components/ui/Dialog';

export function ReviewWorkspacePage() {
  const queryClient = useQueryClient();
  const { data: task, isLoading, isError, isFetching, refetch } = useQuery({
    queryKey: ['next-pending-review'],
    queryFn: ({ signal }) => api.nextPendingReview(undefined, signal),
  });

  if (isLoading) {
    return (
      <div className="space-y-4">
        <Skeleton className="h-14" />
        <div className="grid grid-cols-1 xl:grid-cols-2 gap-4">
          <Skeleton className="h-96" />
          <Skeleton className="h-96" />
        </div>
      </div>
    );
  }

  if (isError) {
    return (
      <Card>
        <CardContent className="py-12 text-center space-y-3">
          <AlertCircle className="h-8 w-8 text-red-400 mx-auto" />
          <p className="text-sm font-medium text-textPrimary">Could not load the review queue</p>
          <Button variant="outline" size="sm" onClick={() => void refetch()} disabled={isFetching}>
            <RefreshCw className="h-3.5 w-3.5" />
            Retry
          </Button>
        </CardContent>
      </Card>
    );
  }

  if (!task) {
    return (
      <div className="space-y-6">
        <div>
          <h1 className="text-xl font-semibold tracking-tight text-textPrimary">
            Review Workspace
          </h1>
          <p className="text-sm text-textMuted">
            Work through evaluated Java pairs awaiting human preference labels.
          </p>
        </div>
        <Card>
          <CardContent className="py-16 text-center space-y-3">
            <CheckCircle2 className="h-10 w-10 text-emerald-400 mx-auto" />
            <h2 className="text-base font-semibold text-textPrimary">All caught up!</h2>
            <p className="text-sm text-textMuted max-w-md mx-auto">
              There are currently no evaluations awaiting review. Run a new evaluation to add items
              to the review queue.
            </p>
            <div className="flex items-center justify-center gap-2 pt-2">
              <Button variant="outline" size="sm" onClick={() => void refetch()} disabled={isFetching}>
                <RefreshCw className="h-3.5 w-3.5" />
                Refresh
              </Button>
              <Link to="/evals/new">
                <Button size="sm">New Evaluation</Button>
              </Link>
            </div>
          </CardContent>
        </Card>
      </div>
    );
  }

  const variantA = task.modelResponses.find((r) => r.variantLabel === 'A');
  const variantB = task.modelResponses.find((r) => r.variantLabel === 'B');

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="space-y-1">
          <div className="flex items-center gap-2.5">
            <h1 className="text-xl font-semibold tracking-tight text-textPrimary">
              Review Queue · #{task.id} ({task.className})
            </h1>
            <TaskStatusBadge status={task.status} />
            <Badge variant={task.executionMode === 'DEMO' ? 'warning' : 'success'}>
              {task.executionMode}
            </Badge>
          </div>
          <p className="text-sm text-textSecondary max-w-4xl">{task.prompt}</p>
        </div>
        <Link to={`/evals/${task.id}`}>
          <Button variant="outline" size="sm">
            Open Full Comparison
          </Button>
        </Link>
      </div>

      {variantA && variantB && (
        <div className="grid grid-cols-1 xl:grid-cols-2 gap-4">
          <CodePanel key={variantA.id} response={variantA} />
          <CodePanel key={variantB.id} response={variantB} />
        </div>
      )}

      <ReviewPanel
        key={task.id}
        task={task}
        showNextButton={false}
        onSubmitted={() => {
          void queryClient.invalidateQueries({ queryKey: ['next-pending-review'] });
        }}
      />
    </div>
  );
}
