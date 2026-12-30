import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { AlertTriangle, Loader2, Play, Plus, Trash2 } from 'lucide-react';
import { api, ApiError } from '@/lib/api';
import { useAuth } from '@/context/AuthContext';
import type { TestCaseInput } from '@/lib/types';
import { Button } from '@/components/ui/Button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/Card';
import { Input, Label, Select, Textarea } from '@/components/ui/Input';
import { Badge } from '@/components/ui/Badge';
import { useToast } from '@/components/ui/Toast';

export function NewEvaluationPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const toast = useToast();

  const { data: status } = useQuery({
    queryKey: ['system-status'],
    queryFn: ({ signal }) => api.systemStatus(signal),
  });
  const { data: problems = [] } = useQuery({
    queryKey: ['demo-problems'],
    queryFn: ({ signal }) => api.demoProblems(signal),
  });

  const [selectedProblemId, setSelectedProblemId] = useState<string>('');
  const [sampleTestsSourceId, setSampleTestsSourceId] = useState<string | null>(null);
  const [prompt, setPrompt] = useState('');
  const [className, setClassName] = useState('Solution');
  const [modelA, setModelA] = useState(user?.defaultModelA ?? 'demo-fast');
  const [modelB, setModelB] = useState(user?.defaultModelB ?? 'demo-readable');
  const [temperatureA, setTemperatureA] = useState(user?.defaultTemperatureA ?? 0.2);
  const [temperatureB, setTemperatureB] = useState(user?.defaultTemperatureB ?? 0.8);
  const [comparisonMode, setComparisonMode] = useState<'strategy' | 'model'>('strategy');
  const [blindReviewEnabled, setBlindReviewEnabled] = useState(false);
  const [proposingTests, setProposingTests] = useState(false);
  const [testCases, setTestCases] = useState<TestCaseInput[]>([]);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string[]>>({});

  useEffect(() => {
    if (!status) return;
    const valid = status.availableModels ?? [];
    if (!modelA || (valid.length > 0 && !valid.includes(modelA))) {
      setModelA(status.defaultModelA);
    }
    if (!modelB || (valid.length > 0 && !valid.includes(modelB))) {
      setModelB(status.defaultModelB);
    }
  }, [status, modelA, modelB]);

  const handleSelectProblem = (problemId: string) => {
    setSelectedProblemId(problemId);
    const problem = problems.find((p) => p.id === problemId);
    if (problem) {
      setPrompt(problem.prompt);
      setClassName(problem.className);
      setTestCases(problem.defaultTestCases.map((tc) => ({ ...tc })));
      setSampleTestsSourceId(problem.id);
      setFieldErrors({});
      setError(null);
    } else if (!problemId) {
      // Keep user edits intact; warn if leftover sample tests came from a catalog problem.
      setFieldErrors({});
      setError(null);
    }
  };

  const handlePromptChange = (nextPrompt: string) => {
    setPrompt(nextPrompt);
    // Clear stale catalog problemId whenever prompt text diverges from the selected fixture.
    if (selectedProblemId) {
      const selected = problems.find((p) => p.id === selectedProblemId);
      if (!selected || selected.prompt.trim() !== nextPrompt.trim()) {
        setSelectedProblemId('');
      }
    }
    setError(null);
  };

  const leftoverSampleTests = Boolean(sampleTestsSourceId && selectedProblemId !== sampleTestsSourceId && testCases.length > 0);
  const leftoverProblemTitle = leftoverSampleTests
    ? problems.find((p) => p.id === sampleTestsSourceId)?.title ?? sampleTestsSourceId
    : null;

  const addTestCase = () => {
    if (testCases.length >= 25) return;
    setTestCases((prev) => [
      ...prev,
      { name: `Test ${prev.length + 1}`, stdin: '', expectedOutput: '' },
    ]);
  };

  const updateTestCase = (index: number, patch: Partial<TestCaseInput>) => {
    setTestCases((prev) => prev.map((tc, i) => (i === index ? { ...tc, ...patch } : tc)));
  };

  const removeTestCase = (index: number) => {
    setTestCases((prev) => prev.filter((_, i) => i !== index));
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setFieldErrors({});

    if (!prompt.trim()) {
      setFieldErrors({ prompt: ['A coding problem prompt is required.'] });
      return;
    }
    if (!/^[A-Za-z][A-Za-z0-9_]{0,63}$/.test(className.trim())) {
      setFieldErrors({
        className: ['Must be a simple ASCII Java class name (e.g. FibonacciSolver).'],
      });
      return;
    }

    setSubmitting(true);
    try {
      const created = await api.createEval({
        prompt: prompt.trim(),
        className: className.trim(),
        problemId: selectedProblemId || undefined,
        modelA: modelA.trim() || undefined,
        modelB: modelB.trim() || undefined,
        temperatureA,
        temperatureB,
        comparisonMode: status?.demoMode ? 'demo' : comparisonMode,
        blindReviewEnabled,
        language: 'java',
        testCases: testCases.filter(
          (tc) => tc.expectedOutput.trim() !== '' || tc.stdin.trim() !== ''
        ),
      });
      toast.success('Evaluation queued', `Task #${created.id} is running.`);
      navigate(`/evals/${created.id}`);
    } catch (err) {
      if (err instanceof ApiError) {
        setError(err.message);
        setFieldErrors(err.fieldErrors);
      } else {
        setError('Could not create evaluation. Please check backend connectivity.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  const modelOptions = status?.availableModels?.length
    ? status.availableModels
    : [modelA, modelB].filter(Boolean);

  return (
    <div className="space-y-6 max-w-5xl">
      <div>
        <h1 className="text-xl font-semibold tracking-tight text-textPrimary">New Evaluation</h1>
        <p className="text-sm text-textMuted">
          Generate two Java 21 solutions in parallel, evaluate them against test cases, and queue
          for human review.
        </p>
      </div>

      {status?.demoMode && (
        <div className="flex items-start gap-3 rounded-lg border border-amber-500/30 bg-amber-500/10 p-3.5 text-xs text-amber-200">
          <AlertTriangle className="h-4 w-4 text-amber-400 shrink-0 mt-0.5" />
          <div>
            <p className="font-semibold text-amber-300">Offline Demonstration Mode Active</p>
            <p className="mt-0.5 text-amber-200/80">
              Solutions are deterministic fixtures from the built-in catalog — not live AI model
              outputs. Choose one of the 10 curated problems below or configure an OpenAI-compatible
              or Ollama provider on the backend for live generation.
            </p>
          </div>
        </div>
      )}

      {status && !status.sandboxAvailable && (
        <div className="flex items-start gap-3 rounded-lg border border-red-500/30 bg-red-500/10 p-3.5 text-xs text-red-300">
          <AlertTriangle className="h-4 w-4 text-red-400 shrink-0 mt-0.5" />
          <div>
            <p className="font-semibold">Isolated Execution Worker Unavailable</p>
            <p className="mt-0.5 text-red-300/80">{status.sandboxMessage}</p>
          </div>
        </div>
      )}

      <form onSubmit={handleSubmit} className="space-y-6" noValidate>
        {error && (
          <div
            role="alert"
            className="rounded-md border border-red-500/40 bg-red-500/10 px-4 py-2.5 text-xs text-red-400"
          >
            {error}
          </div>
        )}

        <Card>
          <CardHeader>
            <CardTitle>Problem Specification</CardTitle>
            <CardDescription>
              Pick an example problem to prefill prompt, class name, and test cases, or enter your own.
            </CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
              <div className="space-y-1.5">
                <Label htmlFor="example-problem">Example Problem Catalog</Label>
                <Select
                  id="example-problem"
                  value={selectedProblemId}
                  onChange={(e) => handleSelectProblem(e.target.value)}
                >
                  <option value="">Custom problem...</option>
                  {problems.map((p) => (
                    <option key={p.id} value={p.id}>
                      [{p.difficulty}] {p.title} ({p.category})
                    </option>
                  ))}
                </Select>
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="class-name">Java Public Class Name</Label>
                <Input
                  id="class-name"
                  value={className}
                  onChange={(e) => setClassName(e.target.value)}
                  placeholder="SumIntegers"
                  required
                />
                {fieldErrors.className && (
                  <p className="text-[11px] text-red-400">{fieldErrors.className[0]}</p>
                )}
              </div>
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="prompt">Coding Problem Prompt</Label>
              <Textarea
                id="prompt"
                rows={4}
                value={prompt}
                onChange={(e) => handlePromptChange(e.target.value)}
                placeholder="Describe the standalone Java 21 program to generate, including stdin input and stdout output format..."
                required
              />
              {fieldErrors.prompt && (
                <p className="text-[11px] text-red-400">{fieldErrors.prompt[0]}</p>
              )}
              {leftoverSampleTests && (
                <div className="mt-2 flex flex-wrap items-center justify-between gap-2 rounded-md border border-amber-500/35 bg-amber-500/10 px-3 py-2 text-xs text-amber-800 dark:text-amber-200">
                  <span>
                    Catalog ID cleared because the prompt changed. Current test cases still originate from{' '}
                    <strong>{leftoverProblemTitle}</strong>.
                  </span>
                  <div className="flex items-center gap-2 shrink-0">
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      onClick={() => {
                        setTestCases([]);
                        setSampleTestsSourceId(null);
                      }}
                    >
                      Clear sample tests
                    </Button>
                    <Button
                      type="button"
                      variant="ghost"
                      size="sm"
                      onClick={() => setSampleTestsSourceId(null)}
                    >
                      Keep tests
                    </Button>
                  </div>
                </div>
              )}
            </div>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Model & Sampling Configuration</CardTitle>
            <CardDescription>
              Variants A and B are generated concurrently with independent sampling temperatures.
            </CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            {!status?.demoMode && (
              <div className="flex flex-wrap items-center justify-between gap-3 rounded-md border border-borderSubtle bg-bg/40 p-3 text-xs">
                <div className="flex flex-wrap items-center gap-2">
                  <Label htmlFor="comparison-mode">Comparison Mode</Label>
                  <Select
                    id="comparison-mode"
                    value={comparisonMode}
                    onChange={(e) => {
                      const next = e.target.value as 'strategy' | 'model';
                      setComparisonMode(next);
                      if (next === 'strategy') {
                        setModelB(modelA);
                        setTemperatureB(temperatureA);
                      }
                    }}
                    className="w-60 h-8 text-xs"
                  >
                    <option value="strategy">Strategy Comparison (same model A/B)</option>
                    <option value="model">Model Comparison (distinct models)</option>
                  </Select>
                </div>
                <label className="flex items-center gap-2 text-textSecondary cursor-pointer">
                  <input
                    type="checkbox"
                    checked={blindReviewEnabled}
                    onChange={(e) => setBlindReviewEnabled(e.target.checked)}
                    className="rounded border-borderSubtle bg-bg"
                  />
                  Enable blind human review (randomize &amp; hide model/strategy until voted)
                </label>
              </div>
            )}
            <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
            <div className="space-y-3 rounded-md border border-borderSubtle bg-bg/40 p-4">
              <div className="flex items-center justify-between">
                <Badge variant="info">Variant A</Badge>
                <span className="text-[11px] text-textMuted font-mono">temp={temperatureA.toFixed(1)}</span>
              </div>
              <div className="space-y-1.5">
                <Label htmlFor="model-a">Model A</Label>
                <Select
                  id="model-a"
                  value={modelA}
                  onChange={(e) => setModelA(e.target.value)}
                >
                  {modelOptions.map((m) => (
                    <option key={m} value={m}>
                      {m}
                    </option>
                  ))}
                </Select>
              </div>
              <div className="space-y-1.5">
                <Label htmlFor="temp-a">Temperature (0.0 – 2.0)</Label>
                <Input
                  id="temp-a"
                  type="number"
                  min={0}
                  max={2}
                  step={0.1}
                  value={temperatureA}
                  onChange={(e) => setTemperatureA(Number(e.target.value))}
                />
              </div>
            </div>

            <div className="space-y-3 rounded-md border border-borderSubtle bg-bg/40 p-4">
              <div className="flex items-center justify-between">
                <Badge variant="violet">Variant B</Badge>
                <span className="text-[11px] text-textMuted font-mono">temp={temperatureB.toFixed(1)}</span>
              </div>
              <div className="space-y-1.5">
                <Label htmlFor="model-b">Model B</Label>
                <Select
                  id="model-b"
                  value={modelB}
                  onChange={(e) => setModelB(e.target.value)}
                >
                  {modelOptions.map((m) => (
                    <option key={m} value={m}>
                      {m}
                    </option>
                  ))}
                </Select>
              </div>
              <div className="space-y-1.5">
                <Label htmlFor="temp-b">Temperature (0.0 – 2.0)</Label>
                <Input
                  id="temp-b"
                  type="number"
                  min={0}
                  max={2}
                  step={0.1}
                  value={temperatureB}
                  onChange={(e) => setTemperatureB(Number(e.target.value))}
                />
              </div>
            </div>
            </div>
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="flex-row items-center justify-between gap-2">
            <div>
              <CardTitle>Correctness Test Cases ({testCases.length}/25)</CardTitle>
              <CardDescription>
                Programs are run with each stdin input and compared using normalized stdout matching.
                Without test cases, correctness is marked Unverified.
              </CardDescription>
            </div>
            <div className="flex items-center gap-2 shrink-0">
              {status?.executionMode === 'OLLAMA' && (
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={proposingTests || !prompt.trim()}
                  onClick={async () => {
                    setProposingTests(true);
                    try {
                      const proposed = await api.proposeTests(prompt.trim(), 5);
                      setTestCases((prev) => [...prev, ...proposed].slice(0, 25));
                      toast.info('Proposed inputs added', 'AI proposals are unverified until you confirm expected outputs.');
                    } catch (err) {
                      toast.error('Proposal failed', err instanceof Error ? err.message : undefined);
                    } finally {
                      setProposingTests(false);
                    }
                  }}
                >
                  {proposingTests && <Loader2 className="h-3.5 w-3.5 animate-spin" />}
                  Propose Inputs (Qwen)
                </Button>
              )}
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={addTestCase}
                disabled={testCases.length >= 25}
              >
                <Plus className="h-3.5 w-3.5" />
                Add Test Case
              </Button>
            </div>
          </CardHeader>
          <CardContent className="space-y-3">
            {testCases.length === 0 ? (
              <p className="rounded-md border border-dashed border-borderSubtle p-6 text-center text-xs text-textMuted">
                No test cases configured yet. Click &quot;Add Test Case&quot; or select a problem
                from the catalog above to verify semantic correctness.
              </p>
            ) : (
              testCases.map((tc, index) => (
                <div
                  key={index}
                  className="rounded-md border border-borderSubtle bg-bg/40 p-3.5 space-y-3"
                >
                  <div className="flex items-center justify-between gap-2">
                    <Input
                      aria-label={`Test case ${index + 1} name`}
                      value={tc.name ?? ''}
                      onChange={(e) => updateTestCase(index, { name: e.target.value })}
                      placeholder={`Test #${index + 1}`}
                      className="max-w-xs h-8 text-xs"
                    />
                    <Button
                      type="button"
                      variant="ghost"
                      size="icon"
                      onClick={() => removeTestCase(index)}
                      aria-label={`Remove test case ${index + 1}`}
                      className="h-8 w-8 text-textMuted hover:text-red-400"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </Button>
                  </div>
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                    <div className="space-y-1">
                      <Label htmlFor={`tc-stdin-${index}`}>Standard Input (stdin)</Label>
                      <Textarea
                        id={`tc-stdin-${index}`}
                        rows={2}
                        className="font-mono text-xs min-h-[60px]"
                        value={tc.stdin}
                        onChange={(e) => updateTestCase(index, { stdin: e.target.value })}
                        placeholder="Optional input passed via stdin"
                      />
                    </div>
                    <div className="space-y-1">
                      <Label htmlFor={`tc-expected-${index}`}>Expected Output (stdout)</Label>
                      <Textarea
                        id={`tc-expected-${index}`}
                        rows={2}
                        className="font-mono text-xs min-h-[60px]"
                        value={tc.expectedOutput}
                        onChange={(e) => updateTestCase(index, { expectedOutput: e.target.value })}
                        placeholder="Exact expected stdout"
                      />
                    </div>
                  </div>
                </div>
              ))
            )}
          </CardContent>
        </Card>

        <div className="flex items-center justify-end gap-3">
          <Button type="button" variant="outline" onClick={() => navigate(-1)}>
            Cancel
          </Button>
          <Button type="submit" disabled={submitting}>
            {submitting ? (
              <Loader2 className="h-4 w-4 animate-spin" />
            ) : (
              <Play className="h-4 w-4" />
            )}
            Generate &amp; Evaluate
          </Button>
        </div>
      </form>
    </div>
  );
}
