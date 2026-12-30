export type UserRole = 'USER' | 'REVIEWER' | 'ADMIN';

export type EvalTaskStatus =
  | 'PENDING'
  | 'GENERATING'
  | 'COMPILING'
  | 'EXECUTING'
  | 'EVALUATED'
  | 'REVIEWED'
  | 'FAILED'
  | 'CANCELLED';

export type ExecutionMode = 'DEMO' | 'LIVE' | 'OLLAMA';

export type CorrectnessStatus =
  | 'PASSED'
  | 'WRONG_ANSWER'
  | 'UNVERIFIED'
  | 'COMPILATION_ERROR'
  | 'RUNTIME_ERROR'
  | 'TIME_LIMIT_EXCEEDED'
  | 'OUTPUT_LIMIT_EXCEEDED'
  | 'EXECUTION_UNAVAILABLE';

export type PreferredVariant = 'A' | 'B' | 'TIE';

export interface UserProfile {
  id: number;
  username: string;
  email: string;
  displayName: string;
  role: UserRole;
  preferredTheme: 'dark' | 'light';
  defaultModelA: string;
  defaultModelB: string;
  defaultTemperatureA: number;
  defaultTemperatureB: number;
  createdAt: string;
}

export interface TestCaseInput {
  name?: string;
  stdin: string;
  expectedOutput: string;
}

export interface TestCaseView {
  id: number;
  ordinalIndex: number;
  name: string;
  stdin: string;
  expectedOutput: string;
}

export interface TestCaseResultView {
  id: number;
  ordinalIndex: number;
  name: string;
  stdin: string;
  expectedOutput: string;
  actualOutput: string;
  passed: boolean;
  status: CorrectnessStatus;
  errorMessage: string;
  executionTimeMs: number;
}

export interface ModelResponseDto {
  id: number;
  variantLabel: 'A' | 'B';
  modelName: string;
  temperature: number;
  generatedCode: string;
  compiled: boolean;
  executionSucceeded: boolean;
  passed: boolean;
  correctnessStatus: CorrectnessStatus;
  stdout: string;
  errorMessage: string;
  compilationTimeMs: number;
  executionTimeMs: number;
  generationLatencyMs: number;
  promptTokens: number | null;
  completionTokens: number | null;
  totalTokens: number | null;
  passedTestCount: number;
  totalTestCount: number;
  demoMode: boolean;
  testResults: TestCaseResultView[];
}

export interface PreferenceReviewResponse {
  id: number;
  preferredVariant: PreferredVariant;
  readabilityScore: number;
  efficiencyScore: number;
  correctnessScore: number;
  maintainabilityScore: number;
  rationale: string;
  reviewerUsername: string | null;
  reviewedAt: string;
}

export interface EvalTaskResponse {
  id: number;
  prompt: string;
  className: string;
  status: EvalTaskStatus;
  executionMode: ExecutionMode;
  problemId: string | null;
  modelA: string;
  modelB: string;
  temperatureA: number;
  temperatureB: number;
  failureMessage: string | null;
  attemptCount: number;
  ownerUsername: string | null;
  createdAt: string;
  updatedAt: string;
  startedAt: string | null;
  completedAt: string | null;
  testCases: TestCaseView[];
  modelResponses: ModelResponseDto[];
  review: PreferenceReviewResponse | null;
}

export interface EvalPageResponse {
  items: EvalTaskResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface CreateEvalPayload {
  prompt: string;
  className: string;
  problemId?: string;
  modelA?: string;
  modelB?: string;
  temperatureA?: number;
  temperatureB?: number;
  testCases?: TestCaseInput[];
}

export interface SubmitReviewPayload {
  preferredVariant: PreferredVariant;
  readabilityScore: number;
  efficiencyScore: number;
  correctnessScore: number;
  maintainabilityScore: number;
  rationale: string;
}

export interface DemoProblemSummary {
  id: string;
  title: string;
  category: string;
  difficulty: string;
  prompt: string;
  className: string;
  summaryA: string;
  summaryB: string;
  defaultTestCases: TestCaseInput[];
}

export interface SystemStatusResponse {
  llmMode: string;
  executionMode: ExecutionMode;
  demoMode: boolean;
  demoSeedEnabled: boolean;
  sandboxMode: string;
  sandboxAvailable: boolean;
  sandboxMessage: string;
  databaseType: string;
  availableModels: string[];
  defaultModelA: string;
  defaultModelB: string;
  compileTimeoutSeconds: number;
  execTimeoutSeconds: number;
  appVersion: string;
  outputComparisonPolicy: string;
}

export interface ModelStatsItem {
  modelName: string;
  totalResponses: number;
  compiledCount: number;
  compileRate: number;
  verifiedCount: number;
  passedCount: number;
  passRate: number;
  wins: number;
  losses: number;
  ties: number;
  winRate: number;
  avgExecutionTimeMs: number;
  avgGenerationLatencyMs: number;
}

export interface DailyTrendPoint {
  date: string;
  evaluations: number;
  reviewed: number;
  failed: number;
  datasetRecords: number;
}

export interface ScoreDistributionItem {
  score: number;
  readability: number;
  efficiency: number;
  correctness: number;
  maintainability: number;
}

export interface FailureCategoryItem {
  category: string;
  count: number;
}

export interface DashboardSummary {
  totalEvaluations: number;
  demoEvaluations: number;
  liveEvaluations: number;
  evaluatedCount: number;
  pendingReviews: number;
  completedReviews: number;
  failedCount: number;
  cancelledCount: number;
  activeCount: number;
  successfulCompilations: number;
  totalModelResponses: number;
  compilationRate: number;
  verifiedResponses: number;
  passedResponses: number;
  testPassRate: number | null;
  avgExecutionTimeMs: number | null;
  availableDatasetRecords: number;
  recentEvaluations: EvalTaskResponse[];
  activityTrend: DailyTrendPoint[];
  modelComparison: ModelStatsItem[];
}

export interface AnalyticsOverview {
  summary: DashboardSummary;
  preferenceDistribution: Array<{ label: string; count: number }>;
  scoreDistribution: ScoreDistributionItem[];
  failureCategories: FailureCategoryItem[];
  datasetGrowth: Array<{ date: string; cumulativeRecords: number }>;
  metricDefinitions: Record<string, string>;
}

export interface DatasetPreviewResponse {
  format: 'sft' | 'dpo' | 'metadata';
  totalRecords: number;
  previewLines: string[];
  truncated: boolean;
  validation: DatasetValidationReport;
}

export interface DatasetValidationReport {
  valid: boolean;
  totalRecords: number;
  excludedTies: number;
  excludedIncomplete: number;
  failedPreferredCount: number;
  invalidJsonLines: number;
  warnings: string[];
}

export interface ExportHistoryItem {
  id: number;
  format: string;
  recordCount: number;
  warningsCount: number;
  filtersSummary: string;
  exportedByUsername: string;
  createdAt: string;
}

export interface ApiErrorPayload {
  timestamp?: string;
  status: number;
  error: string;
  code?: string;
  message: string;
  fieldErrors?: Record<string, string[]>;
}
