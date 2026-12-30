import type { ApiErrorPayload } from './types';

/** Shared error class for both HTTP backend calls and static preview calls. */
export class ApiError extends Error {
  readonly status: number;
  readonly code?: string;
  readonly fieldErrors: Record<string, string[]>;

  constructor(payload: ApiErrorPayload) {
    super(payload.message || payload.error || `HTTP ${payload.status}`);
    this.name = 'ApiError';
    this.status = payload.status;
    this.code = payload.code;
    this.fieldErrors = payload.fieldErrors ?? {};
  }
}
