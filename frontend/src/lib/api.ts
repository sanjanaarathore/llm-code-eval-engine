import type {
  AnalyticsOverview,
  ApiErrorPayload,
  CreateEvalPayload,
  DashboardSummary,
  DatasetPreviewResponse,
  DemoProblemSummary,
  EvalPageResponse,
  EvalTaskResponse,
  ExportHistoryItem,
  OllamaConnectionCheck,
  PreferenceReviewResponse,
  ProviderProfile,
  SubmitReviewPayload,
  SystemStatusResponse,
  TestCaseInput,
  UserProfile,
} from './types';

import { staticDemoApi } from './staticDemoApi';
import { ApiError } from './errors';

export { ApiError };

const API_BASE = (import.meta.env.VITE_API_BASE_URL as string | undefined)?.replace(/\/$/, '') ?? '';
export const IS_STATIC_DEMO = import.meta.env.VITE_STATIC_DEMO === 'true';

type UnauthorizedListener = () => void;
let unauthorizedListener: UnauthorizedListener | null = null;

export function setUnauthorizedListener(listener: UnauthorizedListener | null) {
  unauthorizedListener = listener;
}

function readCookie(name: string): string | null {
  const escaped = name.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  const match = document.cookie.match(new RegExp(`(?:^|; )${escaped}=([^;]*)`));
  return match ? decodeURIComponent(match[1]) : null;
}

let cachedCsrfToken: string | null = null;
let csrfPromise: Promise<string | null> | null = null;

async function ensureCsrfToken(): Promise<string | null> {
  const cookieToken = readCookie('XSRF-TOKEN');
  if (cookieToken) {
    cachedCsrfToken = cookieToken;
    return cookieToken;
  }
  if (cachedCsrfToken) return cachedCsrfToken;
  if (csrfPromise) return csrfPromise;

  csrfPromise = (async () => {
    try {
      const res = await fetch(`${API_BASE}/api/v1/auth/csrf`, {
        method: 'GET',
        credentials: 'include',
      });
      if (!res.ok) return null;
      const fromCookie = readCookie('XSRF-TOKEN');
      if (fromCookie) {
        cachedCsrfToken = fromCookie;
        return fromCookie;
      }
      const data = (await res.json()) as { token?: string };
      cachedCsrfToken = data.token ?? null;
      return cachedCsrfToken;
    } catch {
      return null;
    } finally {
      csrfPromise = null;
    }
  })();

  return csrfPromise;
}

async function parseError(response: Response): Promise<ApiError> {
  try {
    const data = (await response.json()) as Partial<ApiErrorPayload>;
    return new ApiError({
      status: data.status ?? response.status,
      error: data.error ?? response.statusText,
      code: data.code,
      message: data.message ?? statusFallbackMessage(response.status),
      fieldErrors: data.fieldErrors,
    });
  } catch {
    return new ApiError({
      status: response.status,
      error: response.statusText,
      message: statusFallbackMessage(response.status),
    });
  }
}

function statusFallbackMessage(status: number): string {
  switch (status) {
    case 400:
      return 'Invalid request payload.';
    case 401:
      return 'Your session has expired. Please sign in again.';
    case 403:
      return 'You do not have permission to perform this action.';
    case 404:
      return 'The requested resource was not found.';
    case 409:
      return 'This action conflicts with the current resource state.';
    case 422:
      return 'The submitted data could not be processed.';
    case 429:
      return 'Too many requests. Please wait a moment and try again.';
    case 503:
      return 'The service or isolated execution worker is currently unavailable.';
    default:
      return status >= 500
        ? 'An unexpected server error occurred.'
        : `Request failed with status ${status}.`;
  }
}

interface RequestOptions {
  method?: string;
  body?: unknown;
  signal?: AbortSignal;
  skipAuthCallback?: boolean;
}

async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const method = (options.method ?? 'GET').toUpperCase();
  const headers: Record<string, string> = {
    Accept: 'application/json',
  };

  if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }

  if (method !== 'GET' && method !== 'HEAD' && method !== 'OPTIONS') {
    const token = await ensureCsrfToken();
    if (token) {
      headers['X-XSRF-TOKEN'] = token;
    }
  }

  const response = await fetch(`${API_BASE}${path}`, {
    method,
    headers,
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
    credentials: 'include',
    signal: options.signal,
  });

  if (response.status === 401 && !options.skipAuthCallback) {
    unauthorizedListener?.();
  }

  if (!response.ok) {
    throw await parseError(response);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  const text = await response.text();
  if (!text) {
    return undefined as T;
  }
  return JSON.parse(text) as T;
}

export interface EvalQueryParams {
  search?: string;
  status?: string;
  model?: string;
  reviewStatus?: 'reviewed' | 'pending' | 'all';
  mode?: string;
  from?: string;
  to?: string;
  sort?: string;
  page?: number;
  size?: number;
}

export interface ExportFilterParams {
  format: 'sft' | 'dpo' | 'metadata';
  tier?: 'strict' | 'research';
  excludeFailedPreferred?: boolean;
  includeTies?: boolean;
  mode?: string;
  model?: string;
  from?: string;
  to?: string;
}

function toQueryString(params: Record<string, string | number | boolean | undefined>): string {
  const qs = new URLSearchParams();
  Object.entries(params).forEach(([k, v]) => {
    if (v !== undefined && v !== '' && v !== 'all') {
      qs.set(k, String(v));
    }
  });
  const s = qs.toString();
  return s ? `?${s}` : '';
}

const httpApi = {
  // Auth
  csrf: () => ensureCsrfToken(),
  me: (signal?: AbortSignal) =>
    request<UserProfile>('/api/v1/auth/me', { signal, skipAuthCallback: true }),
  login: (username: string, password: string) =>
    request<UserProfile>('/api/v1/auth/login', {
      method: 'POST',
      body: { username, password },
      skipAuthCallback: true,
    }),
  register: (payload: { username: string; email: string; displayName: string; password: string }) =>
    request<UserProfile>('/api/v1/auth/register', {
      method: 'POST',
      body: payload,
      skipAuthCallback: true,
    }),
  logout: () => request<void>('/api/v1/auth/logout', { method: 'POST' }),
  updatePreferences: (payload: {
    displayName?: string;
    preferredTheme?: 'dark' | 'light';
    defaultModelA?: string;
    defaultModelB?: string;
    defaultTemperatureA?: number;
    defaultTemperatureB?: number;
  }) =>
    request<UserProfile>('/api/v1/auth/preferences', {
      method: 'PUT',
      body: payload,
    }),

  // System
  systemStatus: (signal?: AbortSignal) =>
    request<SystemStatusResponse>('/api/v1/system/status', { signal, skipAuthCallback: true }),
  demoProblems: (signal?: AbortSignal) =>
    request<DemoProblemSummary[]>('/api/v1/system/demo-problems', { signal, skipAuthCallback: true }),
  providers: (signal?: AbortSignal) =>
    request<ProviderProfile[]>('/api/v1/system/providers', { signal }),
  discoverOllama: () =>
    request<OllamaConnectionCheck>('/api/v1/system/providers/ollama/discover', { method: 'POST' }),
  testOllamaInference: () =>
    request<OllamaConnectionCheck>('/api/v1/system/providers/ollama/test-inference', { method: 'POST' }),
  proposeTests: (prompt: string, maxCases = 6) =>
    request<TestCaseInput[]>('/api/v1/system/propose-tests', {
      method: 'POST',
      body: { prompt, maxCases },
    }),

  // Evaluations
  createEval: (payload: CreateEvalPayload) =>
    request<EvalTaskResponse>('/api/evals', { method: 'POST', body: payload }),
  getEval: (id: number, signal?: AbortSignal) =>
    request<EvalTaskResponse>(`/api/evals/${id}`, { signal }),
  listEvals: (params: EvalQueryParams = {}, signal?: AbortSignal) =>
    request<EvalPageResponse>(
      `/api/v1/evals${toQueryString({
        search: params.search,
        status: params.status,
        model: params.model,
        reviewStatus: params.reviewStatus,
        mode: params.mode,
        from: params.from,
        to: params.to,
        sort: params.sort,
        page: params.page ?? 0,
        size: params.size ?? 15,
      })}`,
      { signal }
    ),
  nextPendingReview: (excludeId?: number, signal?: AbortSignal) =>
    request<EvalTaskResponse | null>(
      `/api/v1/evals/next-pending${toQueryString({ excludeId })}`,
      { signal }
    ),
  cancelEval: (id: number) =>
    request<EvalTaskResponse>(`/api/v1/evals/${id}/cancel`, { method: 'POST' }),
  retryEval: (id: number, variant?: 'A' | 'B') =>
    request<EvalTaskResponse>(`/api/v1/evals/${id}/retry${toQueryString({ variant })}`, { method: 'POST' }),
  repairEval: (id: number, variant: 'A' | 'B') =>
    request<unknown>(`/api/v1/evals/${id}/repair${toQueryString({ variant })}`, { method: 'POST' }),
  triggerAiReview: (id: number) =>
    request<unknown>(`/api/v1/evals/${id}/ai-review`, { method: 'POST' }),
  getAiReviews: (id: number, signal?: AbortSignal) =>
    request<unknown[]>(`/api/v1/evals/${id}/ai-review`, { signal }),
  deleteEval: (id: number) =>
    request<void>(`/api/v1/evals/${id}`, { method: 'DELETE' }),

  // Reviews
  submitReview: (taskId: number, payload: SubmitReviewPayload) =>
    request<PreferenceReviewResponse>(`/api/evals/${taskId}/review`, {
      method: 'POST',
      body: payload,
    }),

  // Analytics
  dashboard: (signal?: AbortSignal) =>
    request<DashboardSummary>('/api/v1/analytics/dashboard', { signal }),
  analytics: (signal?: AbortSignal) =>
    request<AnalyticsOverview>('/api/v1/analytics/overview', { signal }),

  // Exports
  previewDataset: (params: ExportFilterParams, signal?: AbortSignal) =>
    request<DatasetPreviewResponse>(
      `/api/v1/exports/preview${toQueryString({
        format: params.format,
        tier: params.tier,
        excludeFailedPreferred: params.excludeFailedPreferred,
        includeTies: params.includeTies,
        mode: params.mode,
        model: params.model,
        from: params.from,
        to: params.to,
      })}`,
      { signal }
    ),
  exportHistory: (signal?: AbortSignal) =>
    request<ExportHistoryItem[]>('/api/v1/exports/history', { signal }),
  async downloadDataset(params: ExportFilterParams): Promise<{ filename: string; content: string }> {
    const endpoint =
      params.format === 'dpo'
        ? '/api/export/dpo.jsonl'
        : params.format === 'sft'
          ? '/api/export/sft.jsonl'
          : '/api/export/metadata.jsonl';
    const qs = toQueryString({
      tier: params.tier,
      excludeFailedPreferred: params.excludeFailedPreferred,
      includeTies: params.includeTies,
      mode: params.mode,
      model: params.model,
      from: params.from,
      to: params.to,
    });
    const response = await fetch(`${API_BASE}${endpoint}${qs}`, {
      method: 'GET',
      credentials: 'include',
    });
    if (response.status === 401) {
      unauthorizedListener?.();
    }
    if (!response.ok) {
      throw await parseError(response);
    }
    const content = await response.text();
    const disposition = response.headers.get('Content-Disposition') ?? '';
    const match = disposition.match(/filename="?([^"]+)"?/i);
    const filename = match ? match[1] : `${params.format}-dataset.jsonl`;
    return { filename, content };
  },
};

export const api: typeof httpApi = IS_STATIC_DEMO ? (staticDemoApi as unknown as typeof httpApi) : httpApi;
