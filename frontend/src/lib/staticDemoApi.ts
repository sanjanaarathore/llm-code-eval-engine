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
  ModelResponseDto,
  PreferenceReviewResponse,
  SubmitReviewPayload,
  SystemStatusResponse,
  UserProfile,
} from './types';
import { STATIC_DEMO_PROBLEMS, matchStaticDemoProblem, type StaticDemoProblem } from './demoProblems';
import { ApiError } from './errors';

const STORAGE_KEY = 'codebench-static-preview-state-v2';
const LEGACY_STORAGE_KEY = 'evalengine-static-demo-state-v1';
const USER_KEY = 'codebench-static-preview-user-v2';

interface StaticState {
  schemaVersion: 2;
  nextTaskId: number;
  nextExportId: number;
  tasks: EvalTaskResponse[];
  exports: ExportHistoryItem[];
}

function makeError(status: number, message: string, fieldErrors: Record<string, string[]> = {}) {
  const payload: ApiErrorPayload = {
    status,
    error: status === 404 ? 'Not Found' : status === 409 ? 'Conflict' : 'Bad Request',
    code: status === 400 ? 'UNSUPPORTED_PREVIEW_PROMPT' : undefined,
    message,
    fieldErrors,
  };
  return new ApiError(payload);
}

function buildDemoResponse(
  taskId: number,
  problem: StaticDemoProblem,
  className: string,
  variantLabel: 'A' | 'B',
  modelName: string,
  temperature: number,
  _createdAt: string,
  customTests?: Array<{ name?: string; stdin: string; expectedOutput: string }>
): ModelResponseDto {
  const code = (variantLabel === 'A' ? problem.templateA : problem.templateB).replaceAll('{{CLASS}}', className);
  const tests = customTests ?? problem.defaultTestCases;
  // Static browser preview NEVER runs javac or java — always report NOT_RUN honestly regardless of test edits.
  return {
    id: taskId * 10 + (variantLabel === 'A' ? 1 : 2),
    variantLabel,
    modelName,
    temperature,
    generatedCode: code,
    compiled: false,
    executionSucceeded: false,
    passed: false,
    correctnessStatus: 'NOT_RUN',
    stdout: '',
    errorMessage:
      'Not run in preview: GitHub Pages hosts only the static browser UI with no backend sandbox worker. Run CodeBench AI locally with Docker Compose to compile and execute real tests.',
    compilationTimeMs: 0,
    executionTimeMs: 0,
    generationLatencyMs: 0,
    promptTokens: null,
    completionTokens: null,
    totalTokens: null,
    passedTestCount: 0,
    totalTestCount: tests.length,
    demoMode: true,
    testResults: tests.map((tc, idx) => ({
      id: taskId * 100 + (variantLabel === 'A' ? 10 : 50) + idx,
      ordinalIndex: idx,
      name: tc.name || `Test #${idx + 1}`,
      stdin: tc.stdin,
      expectedOutput: tc.expectedOutput,
      actualOutput: '',
      passed: false,
      status: 'NOT_RUN',
      errorMessage: 'Not run in preview. Start the local Docker stack for isolated javac/java execution.',
      executionTimeMs: 0,
    })),
  };
}

function buildSeedState(): StaticState {
  const now = new Date();
  const iso = (daysAgo: number, minsAgo: number) =>
    new Date(now.getTime() - daysAgo * 86_400_000 - minsAgo * 60_000).toISOString();

  const makeTask = (
    id: number,
    problem: StaticDemoProblem,
    daysAgo: number,
    minsAgo: number,
    review?: {
      preferredVariant: 'A' | 'B' | 'TIE';
      readabilityScore: number;
      efficiencyScore: number;
      correctnessScore: number;
      maintainabilityScore: number;
      rationale: string;
    }
  ): EvalTaskResponse => {
    const createdAt = iso(daysAgo, minsAgo);
    return {
      id,
      prompt: problem.prompt,
      className: problem.className,
      status: review ? 'REVIEWED' : 'EVALUATED',
      executionMode: 'DEMO',
      problemId: problem.id,
      modelA: 'demo-fast',
      modelB: 'demo-readable',
      temperatureA: 0.2,
      temperatureB: 0.8,
      failureMessage: null,
      attemptCount: 1,
      ownerUsername: 'demo-visitor',
      createdAt,
      updatedAt: createdAt,
      startedAt: createdAt,
      completedAt: createdAt,
      testCases: problem.defaultTestCases.map((tc, idx) => ({
        id: id * 100 + idx,
        ordinalIndex: idx,
        name: tc.name || `Test #${idx + 1}`,
        stdin: tc.stdin,
        expectedOutput: tc.expectedOutput,
      })),
      modelResponses: [
        buildDemoResponse(id, problem, problem.className, 'A', 'demo-fast', 0.2, createdAt),
        buildDemoResponse(id, problem, problem.className, 'B', 'demo-readable', 0.8, createdAt),
      ],
      review: review
        ? {
            id: id * 10,
            ...review,
            reviewerUsername: 'demo-visitor',
            reviewedAt: createdAt,
          }
        : null,
    };
  };

  return {
    schemaVersion: 2,
    nextTaskId: 5,
    nextExportId: 1,
    tasks: [
      makeTask(1, STATIC_DEMO_PROBLEMS[0], 2, 120, {
        preferredVariant: 'A',
        readabilityScore: 5,
        efficiencyScore: 5,
        correctnessScore: 5,
        maintainabilityScore: 4,
        rationale: 'Closed-form Gauss formula runs in O(1) time without iterating up to N.',
      }),
      makeTask(2, STATIC_DEMO_PROBLEMS[1], 1, 90, {
        preferredVariant: 'A',
        readabilityScore: 5,
        efficiencyScore: 5,
        correctnessScore: 4,
        maintainabilityScore: 4,
        rationale: 'Iterative constant-space loop eliminates recursion stack overhead and HashMap allocations.',
      }),
      makeTask(3, STATIC_DEMO_PROBLEMS[4], 1, 30, {
        preferredVariant: 'B',
        readabilityScore: 5,
        efficiencyScore: 4,
        correctnessScore: 4,
        maintainabilityScore: 5,
        rationale: 'Regex normalization with StringBuilder.reverse() is concise and easy to audit.',
      }),
      makeTask(4, STATIC_DEMO_PROBLEMS[6], 0, 15),
    ],
    exports: [],
  };
}

function sanitizeLegacyTask(task: EvalTaskResponse): EvalTaskResponse {
  return {
    ...task,
    modelResponses: (task.modelResponses ?? []).map((r) => ({
      ...r,
      compiled: false,
      executionSucceeded: false,
      passed: false,
      correctnessStatus: 'NOT_RUN',
      stdout: '',
      generationLatencyMs: 0,
      passedTestCount: 0,
      errorMessage:
        'Not run in preview: GitHub Pages hosts only the static browser UI with no backend sandbox worker.',
      testResults: (r.testResults ?? []).map((tc) => ({
        ...tc,
        actualOutput: '',
        passed: false,
        status: 'NOT_RUN',
        executionTimeMs: 0,
        errorMessage: 'Not run in preview.',
      })),
    })),
  };
}

function loadState(): StaticState {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (raw) {
      const parsed = JSON.parse(raw) as Partial<StaticState>;
      if (parsed && Array.isArray(parsed.tasks) && parsed.schemaVersion === 2) {
        return {
          schemaVersion: 2,
          nextTaskId: typeof parsed.nextTaskId === 'number' ? parsed.nextTaskId : parsed.tasks.length + 1,
          nextExportId: typeof parsed.nextExportId === 'number' ? parsed.nextExportId : 1,
          tasks: parsed.tasks.map(sanitizeLegacyTask),
          exports: Array.isArray(parsed.exports) ? parsed.exports : [],
        };
      }
    }
    // Migrate legacy v1 state defensively so old compiled flags never leak into UI.
    const legacyRaw = window.localStorage.getItem(LEGACY_STORAGE_KEY);
    if (legacyRaw) {
      const legacy = JSON.parse(legacyRaw) as Partial<StaticState>;
      if (legacy && Array.isArray(legacy.tasks)) {
        const migrated: StaticState = {
          schemaVersion: 2,
          nextTaskId: typeof legacy.nextTaskId === 'number' ? legacy.nextTaskId : legacy.tasks.length + 1,
          nextExportId: typeof legacy.nextExportId === 'number' ? legacy.nextExportId : 1,
          tasks: legacy.tasks.map(sanitizeLegacyTask),
          exports: Array.isArray(legacy.exports) ? legacy.exports : [],
        };
        saveState(migrated);
        window.localStorage.removeItem(LEGACY_STORAGE_KEY);
        return migrated;
      }
    }
  } catch {
    // Fallback to clean seed state if localStorage is corrupted.
  }
  const seed = buildSeedState();
  saveState(seed);
  return seed;
}

export function resetStaticPreviewState(): void {
  try {
    window.localStorage.removeItem(STORAGE_KEY);
    window.localStorage.removeItem(LEGACY_STORAGE_KEY);
  } catch {
    // Ignore storage errors.
  }
  saveState(buildSeedState());
}

function saveState(state: StaticState) {
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
  } catch {
    // Ignore storage quota issues.
  }
}

function getDemoUser(): UserProfile | null {
  try {
    const raw = window.localStorage.getItem(USER_KEY);
    return raw ? (JSON.parse(raw) as UserProfile) : null;
  } catch {
    return null;
  }
}

function createDemoUser(displayName = 'GitHub Pages Visitor', username = 'demo-visitor', email = 'visitor@demo.local'): UserProfile {
  const profile: UserProfile = {
    id: 1,
    username,
    email,
    displayName,
    role: 'USER',
    preferredTheme: 'dark',
    defaultModelA: 'demo-fast',
    defaultModelB: 'demo-readable',
    defaultTemperatureA: 0.2,
    defaultTemperatureB: 0.8,
    createdAt: new Date().toISOString(),
  };
  window.localStorage.setItem(USER_KEY, JSON.stringify(profile));
  return profile;
}

function filterTasksForExport(
  tasks: EvalTaskResponse[],
  params: { format: 'sft' | 'dpo' | 'metadata'; excludeFailedPreferred?: boolean; includeTies?: boolean; mode?: string; model?: string }
) {
  let excludedTies = 0;
  let excludedIncomplete = 0;
  const lines: string[] = [];

  for (const task of [...tasks].sort((a, b) => a.id - b.id)) {
    if (task.status !== 'REVIEWED' || !task.review) {
      excludedIncomplete++;
      continue;
    }
    const isTie = task.review.preferredVariant === 'TIE';
    if (isTie && !(params.format === 'metadata' && params.includeTies)) {
      excludedTies++;
      continue;
    }
    if (params.mode && params.mode !== 'all' && task.executionMode !== params.mode) continue;
    if (params.model) {
      const m = params.model.toLowerCase();
      if (!task.modelA.toLowerCase().includes(m) && !task.modelB.toLowerCase().includes(m)) continue;
    }
    const a = task.modelResponses.find((r) => r.variantLabel === 'A');
    const b = task.modelResponses.find((r) => r.variantLabel === 'B');
    if (!a || !b) continue;

    if (params.format === 'metadata') {
      lines.push(
        JSON.stringify({
          taskId: task.id,
          className: task.className,
          executionMode: task.executionMode,
          modelA: task.modelA,
          modelB: task.modelB,
          preferredVariant: task.review.preferredVariant,
          readabilityScore: task.review.readabilityScore,
          efficiencyScore: task.review.efficiencyScore,
          correctnessScore: task.review.correctnessScore,
          maintainabilityScore: task.review.maintainabilityScore,
          rationale: task.review.rationale,
          reviewedAt: task.review.reviewedAt,
        })
      );
      continue;
    }

    const chosen = task.review.preferredVariant === 'A' ? a : b;
    const rejected = task.review.preferredVariant === 'A' ? b : a;
    if (params.excludeFailedPreferred && !chosen.compiled) continue;

    if (params.format === 'sft') {
      lines.push(
        JSON.stringify({
          prompt: task.prompt,
          completion: chosen.generatedCode,
          model: chosen.modelName,
          executionMode: 'DEMO',
          passed: false,
        })
      );
    } else {
      lines.push(
        JSON.stringify({
          prompt: task.prompt,
          chosen: chosen.generatedCode,
          rejected: rejected.generatedCode,
          readabilityScore: task.review.readabilityScore,
          efficiencyScore: task.review.efficiencyScore,
          correctnessScore: task.review.correctnessScore,
          maintainabilityScore: task.review.maintainabilityScore,
          rationale: task.review.rationale,
          chosenModel: chosen.modelName,
          rejectedModel: rejected.modelName,
          executionMode: 'DEMO',
          chosenPassed: false,
          rejectedPassed: false,
        })
      );
    }
  }

  return { lines, excludedTies, excludedIncomplete };
}

function buildDashboard(tasks: EvalTaskResponse[]): DashboardSummary {
  const evaluatedCount = tasks.filter((t) => t.status === 'EVALUATED').length;
  const completedReviews = tasks.filter((t) => t.status === 'REVIEWED').length;
  const availableDatasetRecords = tasks.filter((t) => t.review && t.review.preferredVariant !== 'TIE').length;

  const trendMap = new Map<string, { date: string; evaluations: number; reviewed: number; failed: number; datasetRecords: number }>();
  const modelMap = new Map<string, { runs: number; wins: number; losses: number; ties: number }>();

  for (const t of tasks) {
    const day = t.createdAt.slice(0, 10);
    const point = trendMap.get(day) ?? { date: day, evaluations: 0, reviewed: 0, failed: 0, datasetRecords: 0 };
    point.evaluations++;
    if (t.status === 'REVIEWED') point.reviewed++;
    if (t.review && t.review.preferredVariant !== 'TIE') point.datasetRecords++;
    trendMap.set(day, point);

    for (const r of t.modelResponses) {
      const m = modelMap.get(r.modelName) ?? { runs: 0, wins: 0, losses: 0, ties: 0 };
      m.runs++;
      if (t.review) {
        if (t.review.preferredVariant === 'TIE') m.ties++;
        else if (t.review.preferredVariant === r.variantLabel) m.wins++;
        else m.losses++;
      }
      modelMap.set(r.modelName, m);
    }
  }

  return {
    totalEvaluations: tasks.length,
    demoEvaluations: tasks.length,
    liveEvaluations: 0,
    evaluatedCount,
    pendingReviews: evaluatedCount,
    completedReviews,
    failedCount: 0,
    cancelledCount: 0,
    activeCount: 0,
    successfulCompilations: 0,
    totalModelResponses: tasks.length * 2,
    compilationRate: 0,
    verifiedResponses: 0,
    passedResponses: 0,
    testPassRate: null,
    avgExecutionTimeMs: null,
    availableDatasetRecords,
    recentEvaluations: [...tasks].sort((a, b) => b.id - a.id).slice(0, 8),
    activityTrend: [...trendMap.values()].sort((a, b) => a.date.localeCompare(b.date)),
    modelComparison: [...modelMap.entries()].map(([modelName, s]) => ({
      modelName,
      totalResponses: s.runs,
      compiledCount: 0,
      compileRate: 0,
      verifiedCount: 0,
      passedCount: 0,
      passRate: 0,
      wins: s.wins,
      losses: s.losses,
      ties: s.ties,
      winRate: s.wins + s.losses > 0 ? (s.wins * 100) / (s.wins + s.losses) : 0,
      avgExecutionTimeMs: 0,
      avgGenerationLatencyMs: 0,
    })),
  };
}

export const staticDemoApi = {
  csrf: async () => 'static-demo-csrf',
  me: async () => {
    const user = getDemoUser();
    if (!user) throw makeError(401, 'Sign in to launch the interactive GitHub Pages demo.');
    return user;
  },
  login: async (username: string) => createDemoUser(username === 'demo' ? 'Demo Developer' : username, username, `${username}@demo.local`),
  register: async (payload: { username: string; email: string; displayName: string }) =>
    createDemoUser(payload.displayName, payload.username, payload.email),
  logout: async () => {
    window.localStorage.removeItem(USER_KEY);
  },
  updatePreferences: async (payload: Partial<UserProfile>) => {
    const current = getDemoUser() ?? createDemoUser();
    const updated = { ...current, ...payload };
    window.localStorage.setItem(USER_KEY, JSON.stringify(updated));
    return updated;
  },
  systemStatus: async (): Promise<SystemStatusResponse> => ({
    llmMode: 'mock',
    executionMode: 'DEMO',
    demoMode: true,
    demoSeedEnabled: true,
    sandboxMode: 'static-browser-demo',
    sandboxAvailable: false,
    sandboxMessage:
      'Static GitHub Pages build — no Spring Boot backend, PostgreSQL, or Docker sandbox-worker is attached. Code comparison, human review, analytics, and JSONL exports run locally in your browser using localStorage.',
    databaseType: 'Browser localStorage (static demo)',
    availableModels: ['demo-fast', 'demo-readable'],
    defaultModelA: 'demo-fast',
    defaultModelB: 'demo-readable',
    compileTimeoutSeconds: 5,
    execTimeoutSeconds: 5,
    appVersion: '1.0.0-pages',
    outputComparisonPolicy:
      'Static demo shows deterministic Java fixture pairs and starter test cases. Run `docker compose up --build` locally for real isolated javac/java execution.',
  }),
  demoProblems: async (): Promise<DemoProblemSummary[]> =>
    STATIC_DEMO_PROBLEMS.map(({ templateA: _a, templateB: _b, sampleStdout: _s, ...summary }) => summary),
  providers: async () => [
    {
      id: 'demo-catalog',
      displayName: 'Static Browser Preview',
      protocol: 'browser-fixture',
      endpoint: 'localStorage',
      enabled: true,
      verified: true,
      local: true,
      requiresApiKey: false,
      allowedModels: ['demo-fast', 'demo-readable'],
      notes: 'GitHub Pages static preview only — no LLM calls or code execution run here.',
      docsUrl: 'https://github.com/sanjanaarathore/llm-code-eval-engine',
    },
  ],
  discoverOllama: async () => ({
    providerId: 'static-preview',
    serviceReachable: false,
    modelInstalled: false,
    inferenceSucceeded: false,
    targetModel: 'qwen2.5-coder:3b',
    message: 'Static browser preview cannot reach local Ollama. Run CodeBench AI locally with .\\scripts\\start-local-ai.ps1.',
    modelDigest: null,
    latencyMs: null,
    checkedAt: new Date().toISOString(),
    discoveredModels: [],
  }),
  testOllamaInference: async () => ({
    providerId: 'static-preview',
    serviceReachable: false,
    modelInstalled: false,
    inferenceSucceeded: false,
    targetModel: 'qwen2.5-coder:3b',
    message: 'Static browser preview cannot execute inference.',
    modelDigest: null,
    latencyMs: null,
    checkedAt: new Date().toISOString(),
    discoveredModels: [],
  }),
  proposeTests: async () => {
    throw makeError(400, 'AI test proposal requires local Ollama (qwen2.5-coder:3b) or a configured live backend.');
  },
  repairEval: async () => {
    throw makeError(400, 'Automated repair requires local Ollama or a configured live backend.');
  },
  triggerAiReview: async () => {
    throw makeError(400, 'AI reviewer requires local Ollama or a configured live backend.');
  },
  getAiReviews: async () => [],
  createEval: async (payload: CreateEvalPayload): Promise<EvalTaskResponse> => {
    const matched = matchStaticDemoProblem(payload.prompt, payload.problemId);
    if (!matched) {
      const titles = STATIC_DEMO_PROBLEMS.map((p) => p.title).join(', ');
      throw makeError(
        400,
        `Static preview only includes the 10 curated catalog problems (${titles}). Select an exact catalog problem above without altering its prompt, or run CodeBench AI locally with Ollama (qwen2.5-coder:3b) for custom prompts.`,
        {
          prompt: ['Unsupported custom prompt in static browser preview.'],
        }
      );
    }
    const state = loadState();
    const id = state.nextTaskId++;
    const now = new Date().toISOString();
    const task: EvalTaskResponse = {
      id,
      prompt: payload.prompt,
      className: payload.className,
      status: 'EVALUATED',
      executionMode: 'DEMO',
      problemId: matched.id,
      modelA: payload.modelA || 'demo-fast',
      modelB: payload.modelB || 'demo-readable',
      temperatureA: payload.temperatureA ?? 0.2,
      temperatureB: payload.temperatureB ?? 0.8,
      failureMessage: null,
      attemptCount: 1,
      ownerUsername: getDemoUser()?.username ?? 'demo-visitor',
      createdAt: now,
      updatedAt: now,
      startedAt: now,
      completedAt: now,
      testCases: (payload.testCases ?? matched.defaultTestCases).map((tc, idx) => ({
        id: id * 100 + idx,
        ordinalIndex: idx,
        name: tc.name || `Test #${idx + 1}`,
        stdin: tc.stdin,
        expectedOutput: tc.expectedOutput,
      })),
      modelResponses: [
        buildDemoResponse(id, matched, payload.className, 'A', payload.modelA || 'demo-fast', payload.temperatureA ?? 0.2, now, payload.testCases),
        buildDemoResponse(id, matched, payload.className, 'B', payload.modelB || 'demo-readable', payload.temperatureB ?? 0.8, now, payload.testCases),
      ],
      review: null,
    };
    state.tasks.push(task);
    saveState(state);
    return task;
  },
  getEval: async (id: number): Promise<EvalTaskResponse> => {
    const task = loadState().tasks.find((t) => t.id === id);
    if (!task) throw makeError(404, `Evaluation task ${id} was not found.`);
    return task;
  },
  listEvals: async (params: {
    search?: string;
    status?: string;
    model?: string;
    reviewStatus?: 'reviewed' | 'pending' | 'all';
    mode?: string;
    sort?: string;
    page?: number;
    size?: number;
  } = {}): Promise<EvalPageResponse> => {
    let items = [...loadState().tasks];
    if (params.search) {
      const q = params.search.toLowerCase();
      items = items.filter((t) => t.prompt.toLowerCase().includes(q) || t.className.toLowerCase().includes(q));
    }
    if (params.status && params.status !== 'all') items = items.filter((t) => t.status === params.status);
    if (params.reviewStatus === 'reviewed') items = items.filter((t) => t.status === 'REVIEWED');
    if (params.reviewStatus === 'pending') items = items.filter((t) => t.status === 'EVALUATED');
    if (params.mode && params.mode !== 'all') items = items.filter((t) => t.executionMode === params.mode);
    if (params.model) {
      const m = params.model.toLowerCase();
      items = items.filter((t) => t.modelA.toLowerCase().includes(m) || t.modelB.toLowerCase().includes(m));
    }
    items.sort((a, b) => (params.sort === 'createdAt,asc' ? a.id - b.id : params.sort === 'className,asc' ? a.className.localeCompare(b.className) : b.id - a.id));
    const page = params.page ?? 0;
    const size = params.size ?? 15;
    const slice = items.slice(page * size, (page + 1) * size);
    return { items: slice, page, size, totalElements: items.length, totalPages: Math.max(1, Math.ceil(items.length / size)) };
  },
  nextPendingReview: async (excludeId?: number): Promise<EvalTaskResponse | null> =>
    loadState().tasks.find((t) => t.status === 'EVALUATED' && t.id !== excludeId) ?? null,
  cancelEval: async (id: number) => {
    const task = loadState().tasks.find((t) => t.id === id);
    if (!task) throw makeError(404, 'Evaluation not found.');
    return task;
  },
  retryEval: async (id: number) => {
    const task = loadState().tasks.find((t) => t.id === id);
    if (!task) throw makeError(404, 'Evaluation not found.');
    return task;
  },
  deleteEval: async (id: number) => {
    const state = loadState();
    state.tasks = state.tasks.filter((t) => t.id !== id);
    saveState(state);
  },
  submitReview: async (taskId: number, payload: SubmitReviewPayload): Promise<PreferenceReviewResponse> => {
    const state = loadState();
    const task = state.tasks.find((t) => t.id === taskId);
    if (!task) throw makeError(404, 'Evaluation not found.');
    if (task.review) throw makeError(409, 'A review has already been submitted for this task.');
    const review: PreferenceReviewResponse = {
      id: Date.now(),
      ...payload,
      reviewerUsername: getDemoUser()?.username ?? 'demo-visitor',
      reviewedAt: new Date().toISOString(),
    };
    task.review = review;
    task.status = 'REVIEWED';
    task.updatedAt = review.reviewedAt;
    saveState(state);
    return review;
  },
  dashboard: async (): Promise<DashboardSummary> => buildDashboard(loadState().tasks),
  analytics: async (): Promise<AnalyticsOverview> => {
    const tasks = loadState().tasks;
    const summary = buildDashboard(tasks);
    let prefA = 0, prefB = 0, prefTie = 0;
    const buckets = [1, 2, 3, 4, 5].map((score) => ({ score, readability: 0, efficiency: 0, correctness: 0, maintainability: 0 }));
    const growthMap = new Map<string, number>();

    for (const t of tasks) {
      if (!t.review) continue;
      if (t.review.preferredVariant === 'A') prefA++;
      else if (t.review.preferredVariant === 'B') prefB++;
      else prefTie++;
      buckets[t.review.readabilityScore - 1].readability++;
      buckets[t.review.efficiencyScore - 1].efficiency++;
      buckets[t.review.correctnessScore - 1].correctness++;
      buckets[t.review.maintainabilityScore - 1].maintainability++;
      if (t.review.preferredVariant !== 'TIE') {
        const day = t.review.reviewedAt.slice(0, 10);
        growthMap.set(day, (growthMap.get(day) ?? 0) + 1);
      }
    }
    let cumulative = 0;
    const datasetGrowth = [...growthMap.entries()]
      .sort(([a], [b]) => a.localeCompare(b))
      .map(([date, count]) => ({ date, cumulativeRecords: (cumulative += count) }));

    return {
      summary,
      preferenceDistribution: [
        { label: 'Solution A', count: prefA },
        { label: 'Solution B', count: prefB },
        { label: 'Tie', count: prefTie },
      ],
      scoreDistribution: buckets,
      failureCategories: [],
      datasetGrowth,
      metricDefinitions: {
        'Static Demo Mode': 'GitHub Pages hosts only the static frontend with browser localStorage. No live javac execution or LLM API runs here; run Docker Compose locally for full backend metrics.',
        'Model Win Rate': 'wins / (wins + losses) across decisive human preference reviews (ties excluded).',
        'Exportable Dataset Records': 'Count of reviewed evaluations selecting A or B (ties excluded).',
      },
    };
  },
  previewDataset: async (params: { format: 'sft' | 'dpo' | 'metadata'; excludeFailedPreferred?: boolean; includeTies?: boolean; mode?: string; model?: string }): Promise<DatasetPreviewResponse> => {
    const { lines, excludedTies, excludedIncomplete } = filterTasksForExport(loadState().tasks, params);
    return {
      format: params.format,
      totalRecords: lines.length,
      previewLines: lines.slice(0, 25),
      truncated: lines.length > 25,
      validation: {
        valid: true,
        totalRecords: lines.length,
        excludedTies,
        excludedIncomplete,
        failedPreferredCount: 0,
        invalidJsonLines: 0,
        warnings: ['Static GitHub Pages demo: records were prepared in your browser using deterministic fixtures (not compiled by sandbox-worker).'],
      },
    };
  },
  exportHistory: async (): Promise<ExportHistoryItem[]> => loadState().exports,
  downloadDataset: async (params: { format: 'sft' | 'dpo' | 'metadata'; excludeFailedPreferred?: boolean; includeTies?: boolean; mode?: string; model?: string }) => {
    const state = loadState();
    const { lines } = filterTasksForExport(state.tasks, params);
    state.exports.unshift({
      id: state.nextExportId++,
      format: params.format,
      recordCount: lines.length,
      warningsCount: 1,
      filtersSummary: params.mode ? `mode=${params.mode}` : 'none',
      exportedByUsername: getDemoUser()?.username ?? 'demo-visitor',
      createdAt: new Date().toISOString(),
    });
    saveState(state);
    return {
      filename: `${params.format}-dataset.jsonl`,
      content: lines.length ? `${lines.join('\n')}\n` : '',
    };
  },
};
