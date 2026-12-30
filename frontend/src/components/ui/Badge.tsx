import React from 'react';
import { cn, getCorrectnessLabel, getStatusLabel } from '@/lib/utils';
import type { CorrectnessStatus, EvalTaskStatus, ExecutionMode } from '@/lib/types';

export interface BadgeProps extends React.HTMLAttributes<HTMLSpanElement> {
  variant?: 'default' | 'success' | 'warning' | 'danger' | 'info' | 'violet';
}

export function Badge({ className, variant = 'default', ...props }: BadgeProps) {
  const styles = {
    default: 'bg-surfaceElevated text-textSecondary border-borderSubtle',
    success: 'bg-emerald-500/10 text-emerald-700 dark:text-emerald-400 border-emerald-500/30',
    warning: 'bg-amber-500/10 text-amber-700 dark:text-amber-400 border-amber-500/30',
    danger: 'bg-red-500/10 text-red-700 dark:text-red-400 border-red-500/30',
    info: 'bg-blue-500/10 text-blue-700 dark:text-blue-400 border-blue-500/30',
    violet: 'bg-violet-500/10 text-violet-700 dark:text-violet-400 border-violet-500/30',
  };
  return (
    <span
      className={cn(
        'inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 text-[11px] font-medium whitespace-nowrap',
        styles[variant],
        className
      )}
      {...props}
    />
  );
}

export function TaskStatusBadge({ status }: { status: EvalTaskStatus }) {
  const variant = (() => {
    switch (status) {
      case 'REVIEWED':
        return 'success';
      case 'EVALUATED':
        return 'info';
      case 'PARTIAL':
        return 'warning';
      case 'FAILED':
        return 'danger';
      case 'CANCELLED':
        return 'warning';
      default:
        return 'violet';
    }
  })();
  const isSpinning =
    status === 'GENERATING' || status === 'COMPILING' || status === 'EXECUTING';
  return (
    <Badge variant={variant}>
      {isSpinning && (
        <span className="h-1.5 w-1.5 rounded-full bg-current animate-pulse" aria-hidden="true" />
      )}
      {getStatusLabel(status)}
    </Badge>
  );
}

export function CorrectnessBadge({ status }: { status: CorrectnessStatus }) {
  const variant = (() => {
    switch (status) {
      case 'PASSED':
        return 'success';
      case 'UNVERIFIED':
        return 'warning';
      case 'NOT_RUN':
        return 'default';
      case 'EXTRACTION_FAILED':
      case 'WRONG_ANSWER':
      case 'COMPILATION_ERROR':
      case 'RUNTIME_ERROR':
      case 'TIME_LIMIT_EXCEEDED':
      case 'OUTPUT_LIMIT_EXCEEDED':
      case 'EXECUTION_UNAVAILABLE':
        return 'danger';
    }
  })();
  return <Badge variant={variant}>{getCorrectnessLabel(status)}</Badge>;
}

export function ModeBadge({ mode }: { mode: ExecutionMode }) {
  return (
    <Badge variant={mode === 'DEMO' ? 'warning' : 'success'}>
      <span className="h-1.5 w-1.5 rounded-full bg-current" aria-hidden="true" />
      {mode === 'DEMO' ? 'Demo Mode' : mode === 'OLLAMA' ? 'Ollama Local' : 'Live LLM'}
    </Badge>
  );
}
