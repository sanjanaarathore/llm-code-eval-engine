import { useState } from 'react';
import Editor from '@monaco-editor/react';
import type { editor as MonacoEditor } from 'monaco-editor/esm/vs/editor/editor.api';
import '@/lib/monacoSetup';
import {
  Check,
  ChevronDown,
  ChevronUp,
  Copy,
  Maximize2,
  Minimize2,
  Terminal,
  AlertTriangle,
  Clock,
  Cpu,
} from 'lucide-react';
import type { ModelResponseDto } from '@/lib/types';
import { cn, formatDuration } from '@/lib/utils';
import { useTheme } from '@/lib/theme';
import { Badge, CorrectnessBadge } from '@/components/ui/Badge';
import { Button } from '@/components/ui/Button';

interface CodePanelProps {
  response: ModelResponseDto;
  onEditorMount?: (editor: MonacoEditor.IStandaloneCodeEditor) => void;
}

export function CodePanel({ response, onEditorMount }: CodePanelProps) {
  const { theme } = useTheme();
  const [copied, setCopied] = useState(false);
  const [collapsed, setCollapsed] = useState(false);
  const [fullscreen, setFullscreen] = useState(false);
  const [activeTab, setActiveTab] = useState<'tests' | 'stdout' | 'diagnostics'>(
    response.testResults.length > 0 ? 'tests' : response.errorMessage ? 'diagnostics' : 'stdout'
  );

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(response.generatedCode || '');
      setCopied(true);
      setTimeout(() => setCopied(false), 1800);
    } catch {
      // Clipboard API may be blocked in insecure contexts.
    }
  };

  const panelBody = (
    <div
      className={cn(
        'flex flex-col rounded-lg border border-borderSubtle bg-surface overflow-hidden',
        fullscreen && 'fixed inset-4 z-50 shadow-2xl'
      )}
    >
      {/* Header */}
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-borderSubtle bg-surfaceElevated/60 px-4 py-2.5">
        <div className="flex items-center gap-2 min-w-0">
          <Badge variant={response.variantLabel === 'A' ? 'info' : 'violet'}>
            Solution {response.variantLabel}
          </Badge>
          <span className="truncate font-mono text-xs text-textSecondary">
            {response.modelName}
          </span>
          {response.modelName !== 'Anonymous Candidate' && (
            <span className="hidden sm:inline text-[11px] text-textMuted">
              temp={response.temperature.toFixed(1)}
              {response.strategyLabel ? ` · ${response.strategyLabel}` : ''}
            </span>
          )}
          {response.isDuplicate && <Badge variant="warning">Duplicate</Badge>}
          {response.demoMode && <Badge variant="warning">Demo</Badge>}
        </div>

        <div className="flex items-center gap-1.5">
          <CorrectnessBadge status={response.correctnessStatus} />
          <Button
            variant="ghost"
            size="icon"
            onClick={handleCopy}
            title="Copy Java code"
            aria-label={`Copy solution ${response.variantLabel} code`}
            className="h-7 w-7"
          >
            {copied ? (
              <Check className="h-3.5 w-3.5 text-emerald-400" />
            ) : (
              <Copy className="h-3.5 w-3.5" />
            )}
          </Button>
          <Button
            variant="ghost"
            size="icon"
            onClick={() => setFullscreen((prev) => !prev)}
            title={fullscreen ? 'Exit fullscreen' : 'Fullscreen code view'}
            aria-label={fullscreen ? 'Exit fullscreen' : 'Open fullscreen code view'}
            className="h-7 w-7"
          >
            {fullscreen ? (
              <Minimize2 className="h-3.5 w-3.5" />
            ) : (
              <Maximize2 className="h-3.5 w-3.5" />
            )}
          </Button>
          {!fullscreen && (
            <Button
              variant="ghost"
              size="icon"
              onClick={() => setCollapsed((prev) => !prev)}
              title={collapsed ? 'Expand panel' : 'Collapse panel'}
              aria-label={collapsed ? 'Expand panel' : 'Collapse panel'}
              className="h-7 w-7"
            >
              {collapsed ? (
                <ChevronDown className="h-3.5 w-3.5" />
              ) : (
                <ChevronUp className="h-3.5 w-3.5" />
              )}
            </Button>
          )}
        </div>
      </div>

      {/* Metrics bar */}
      <div className="flex flex-wrap items-center gap-x-4 gap-y-1 border-b border-borderSubtle/70 bg-bg/60 px-4 py-1.5 text-[11px] text-textMuted">
        {response.correctnessStatus === 'NOT_RUN' ? (
          <>
            <span className="inline-flex items-center gap-1 text-textSecondary font-medium">
              <span className="h-1.5 w-1.5 rounded-full bg-slate-400" />
              Not run in preview
            </span>
            <span>Compile: Not run in preview</span>
            <span>Run: Not run in preview</span>
            <span>
              Tests: {response.totalTestCount > 0 ? `${response.totalTestCount} configured (not run)` : 'None configured'}
            </span>
          </>
        ) : (
          <>
            <span className="inline-flex items-center gap-1">
              <span
                className={cn(
                  'h-1.5 w-1.5 rounded-full',
                  response.compiled ? 'bg-emerald-400' : 'bg-red-400'
                )}
              />
              {response.correctnessStatus === 'EXTRACTION_FAILED'
                ? 'Extraction failed'
                : response.compiled
                  ? 'Compiled'
                  : 'Compile failed'}
            </span>
            <span className="inline-flex items-center gap-1">
              <Clock className="h-3 w-3" />
              Gen: {response.generationLatencyMs > 0 ? formatDuration(response.generationLatencyMs) : '—'}
            </span>
            <span>Compile: {formatDuration(response.compilationTimeMs)}</span>
            <span className="inline-flex items-center gap-1">
              <Cpu className="h-3 w-3" />
              Run: {formatDuration(response.executionTimeMs)}
            </span>
            {response.totalTestCount > 0 ? (
              <span
                className={cn(
                  'font-medium',
                  response.passedTestCount === response.totalTestCount
                    ? 'text-emerald-400'
                    : 'text-amber-400'
                )}
              >
                {response.passedTestCount} / {response.totalTestCount} tests passed
              </span>
            ) : (
              <span className="text-amber-400">No correctness tests</span>
            )}
            {response.totalTokens !== null && (
              <span>{response.totalTokens} tokens</span>
            )}
          </>
        )}
      </div>

      {!collapsed && (
        <>
          {/* Code editor */}
          <div className={cn('w-full border-b border-borderSubtle', fullscreen ? 'flex-1 min-h-[300px]' : 'h-[360px]')}>
            <Editor
              height="100%"
              language="java"
              theme={theme === 'dark' ? 'vs-dark' : 'vs'}
              value={response.generatedCode || '// No code generated.'}
              onMount={(editor) => onEditorMount?.(editor)}
              options={{
                readOnly: true,
                minimap: { enabled: false },
                fontSize: 12,
                fontFamily: 'JetBrains Mono, Fira Code, ui-monospace, monospace',
                lineNumbers: 'on',
                scrollBeyondLastLine: false,
                automaticLayout: true,
                renderLineHighlight: 'line',
                padding: { top: 10, bottom: 10 },
                wordWrap: 'on',
              }}
            />
          </div>

          {/* Results tabs */}
          <div className="flex flex-col bg-bg/40">
            <div className="flex items-center gap-1 border-b border-borderSubtle/70 px-3 pt-1.5">
              <button
                type="button"
                onClick={() => setActiveTab('tests')}
                className={cn(
                  'px-2.5 py-1.5 text-xs font-medium border-b-2 transition-colors',
                  activeTab === 'tests'
                    ? 'border-accent text-accent'
                    : 'border-transparent text-textMuted hover:text-textPrimary'
                )}
              >
                Test Cases ({response.testResults.length})
              </button>
              <button
                type="button"
                onClick={() => setActiveTab('stdout')}
                className={cn(
                  'inline-flex items-center gap-1 px-2.5 py-1.5 text-xs font-medium border-b-2 transition-colors',
                  activeTab === 'stdout'
                    ? 'border-accent text-accent'
                    : 'border-transparent text-textMuted hover:text-textPrimary'
                )}
              >
                <Terminal className="h-3 w-3" />
                Stdout
              </button>
              <button
                type="button"
                onClick={() => setActiveTab('diagnostics')}
                className={cn(
                  'inline-flex items-center gap-1 px-2.5 py-1.5 text-xs font-medium border-b-2 transition-colors',
                  activeTab === 'diagnostics'
                    ? 'border-accent text-accent'
                    : 'border-transparent text-textMuted hover:text-textPrimary'
                )}
              >
                <AlertTriangle className="h-3 w-3" />
                Diagnostics
                {response.errorMessage && (
                  <span className="h-1.5 w-1.5 rounded-full bg-red-400" />
                )}
              </button>
            </div>

            <div className="max-h-56 overflow-y-auto p-3 text-xs">
              {activeTab === 'tests' && (
                <>
                  {response.testResults.length === 0 ? (
                    <p className="text-textMuted">
                      No test cases were configured for this evaluation. Semantic correctness has
                      not been verified.
                    </p>
                  ) : (
                    <div className="space-y-2">
                      {response.testResults.map((tc) => (
                        <div
                          key={tc.id}
                          className="rounded-md border border-borderSubtle bg-surface p-2.5 space-y-1.5"
                        >
                          <div className="flex items-center justify-between gap-2">
                            <span className="font-medium text-textPrimary">
                              {tc.name || `Test #${tc.ordinalIndex + 1}`}
                            </span>
                            <div className="flex items-center gap-2">
                              <span className="text-[11px] text-textMuted">
                                {formatDuration(tc.executionTimeMs)}
                              </span>
                              <CorrectnessBadge status={tc.status} />
                            </div>
                          </div>
                          {tc.stdin && (
                            <div>
                              <span className="text-[10px] uppercase tracking-wider text-textMuted">
                                Input
                              </span>
                              <pre className="mt-0.5 rounded bg-bg px-2 py-1 font-mono text-[11px] text-textSecondary whitespace-pre-wrap break-all">
                                {tc.stdin}
                              </pre>
                            </div>
                          )}
                          <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                            <div>
                              <span className="text-[10px] uppercase tracking-wider text-textMuted">
                                Expected
                              </span>
                              <pre className="mt-0.5 rounded bg-bg px-2 py-1 font-mono text-[11px] text-emerald-400/90 whitespace-pre-wrap break-all">
                                {tc.expectedOutput || '(empty)'}
                              </pre>
                            </div>
                            <div>
                              <span className="text-[10px] uppercase tracking-wider text-textMuted">
                                Actual
                              </span>
                              <pre
                                className={cn(
                                  'mt-0.5 rounded bg-bg px-2 py-1 font-mono text-[11px] whitespace-pre-wrap break-all',
                                  tc.status === 'NOT_RUN'
                                    ? 'text-textMuted'
                                    : tc.passed
                                      ? 'text-emerald-400/90'
                                      : 'text-red-400'
                                )}
                              >
                                {tc.status === 'NOT_RUN' ? 'Not run in preview' : tc.actualOutput || '(empty)'}
                              </pre>
                            </div>
                          </div>
                          {tc.errorMessage && !tc.passed && (
                            <p className="font-mono text-[11px] text-red-400 whitespace-pre-wrap">
                              {tc.errorMessage}
                            </p>
                          )}
                        </div>
                      ))}
                    </div>
                  )}
                </>
              )}

              {activeTab === 'stdout' && (
                <pre className="font-mono text-[11px] text-textSecondary whitespace-pre-wrap break-words">
                  {response.correctnessStatus === 'NOT_RUN'
                    ? 'Not run in preview — no Java process executes in the browser.'
                    : response.stdout || '(no standard output)'}
                </pre>
              )}

              {activeTab === 'diagnostics' && (
                <pre
                  className={cn(
                    'font-mono text-[11px] whitespace-pre-wrap break-words',
                    response.errorMessage ? 'text-red-400' : 'text-textMuted'
                  )}
                >
                  {response.errorMessage || 'No compilation or runtime errors reported.'}
                </pre>
              )}
            </div>
          </div>
        </>
      )}
    </div>
  );

  return (
    <>
      {fullscreen && (
        <div
          className="fixed inset-0 z-40 bg-black/70"
          onClick={() => setFullscreen(false)}
          aria-hidden="true"
        />
      )}
      {panelBody}
    </>
  );
}
