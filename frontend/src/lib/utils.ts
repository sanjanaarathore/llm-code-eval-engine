import { clsx, type ClassValue } from 'clsx';
import { twMerge } from 'tailwind-merge';
import type { CorrectnessStatus, EvalTaskStatus } from './types';

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs));
}

export function formatDateTime(value: string | null | undefined): string {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '—';
  return date.toLocaleString(undefined, {
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function formatDuration(ms: number | null | undefined): string {
  if (ms === null || ms === undefined) return '—';
  if (ms < 1000) return `${Math.round(ms)} ms`;
  return `${(ms / 1000).toFixed(2)} s`;
}

export function formatPercent(value: number | null | undefined): string {
  if (value === null || value === undefined || Number.isNaN(value)) return 'N/A';
  return `${value.toFixed(1)}%`;
}

export function getStatusLabel(status: EvalTaskStatus): string {
  switch (status) {
    case 'PENDING':
      return 'Pending';
    case 'GENERATING':
      return 'Generating';
    case 'COMPILING':
      return 'Compiling';
    case 'EXECUTING':
      return 'Executing';
    case 'EVALUATED':
      return 'Ready for Review';
    case 'PARTIAL':
      return 'Partial Completion';
    case 'REVIEWED':
      return 'Reviewed';
    case 'FAILED':
      return 'Failed';
    case 'CANCELLED':
      return 'Cancelled';
  }
}

export function getCorrectnessLabel(status: CorrectnessStatus): string {
  switch (status) {
    case 'PASSED':
      return 'Passed';
    case 'WRONG_ANSWER':
      return 'Wrong Answer';
    case 'UNVERIFIED':
      return 'Unverified';
    case 'NOT_RUN':
      return 'Not run in preview';
    case 'EXTRACTION_FAILED':
      return 'Extraction Failed';
    case 'COMPILATION_ERROR':
      return 'Compile Error';
    case 'RUNTIME_ERROR':
      return 'Runtime Error';
    case 'TIME_LIMIT_EXCEEDED':
      return 'Timeout';
    case 'OUTPUT_LIMIT_EXCEEDED':
      return 'Output Limit';
    case 'EXECUTION_UNAVAILABLE':
      return 'Worker Unavailable';
  }
}

export function isActiveStatus(status: EvalTaskStatus): boolean {
  return (
    status === 'PENDING' ||
    status === 'GENERATING' ||
    status === 'COMPILING' ||
    status === 'EXECUTING'
  );
}

export function sanitizeCsvOrFilename(name: string): string {
  return name.replace(/[^a-zA-Z0-9._-]/g, '_');
}
