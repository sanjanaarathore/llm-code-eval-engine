import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertTriangle, CheckCircle2, Download, Loader2 } from 'lucide-react';
import { api } from '@/lib/api';
import { cn, formatDateTime } from '@/lib/utils';
import { Button } from '@/components/ui/Button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/Card';
import { Input, Label, Select } from '@/components/ui/Input';
import { Badge } from '@/components/ui/Badge';
import { Skeleton } from '@/components/ui/Dialog';
import { useToast } from '@/components/ui/Toast';

type DatasetFormat = 'sft' | 'dpo' | 'metadata';

export function DatasetsPage() {
  const queryClient = useQueryClient();
  const toast = useToast();

  const [format, setFormat] = useState<DatasetFormat>('dpo');
  const [tier, setTier] = useState<'strict' | 'research'>('research');
  const [mode, setMode] = useState('all');
  const [model, setModel] = useState('');
  const [excludeFailedPreferred, setExcludeFailedPreferred] = useState(false);
  const [includeTies, setIncludeTies] = useState(false);
  const [downloading, setDownloading] = useState(false);

  const filterParams = {
    format,
    tier,
    mode: mode === 'all' ? undefined : mode,
    model: model.trim() || undefined,
    excludeFailedPreferred,
    includeTies: format === 'metadata' ? includeTies : false,
  };

  const { data: preview, isLoading, isError, refetch } = useQuery({
    queryKey: ['dataset-preview', filterParams],
    queryFn: ({ signal }) => api.previewDataset(filterParams, signal),
  });

  const { data: history = [], isError: historyError } = useQuery({
    queryKey: ['export-history'],
    queryFn: ({ signal }) => api.exportHistory(signal),
  });

  const handleDownload = async () => {
    setDownloading(true);
    try {
      const { filename, content } = await api.downloadDataset(filterParams);
      const blob = new Blob([content], { type: 'application/x-ndjson;charset=utf-8' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = filename;
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
      toast.success('Dataset downloaded', `Saved ${filename}`);
      void queryClient.invalidateQueries({ queryKey: ['export-history'] });
    } catch (err) {
      toast.error('Export failed', err instanceof Error ? err.message : undefined);
    } finally {
      setDownloading(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap sm:flex-nowrap items-start sm:items-center justify-between gap-4">
        <div className="max-w-2xl">
          <h1 className="text-xl font-semibold tracking-tight text-textPrimary">
            Dataset Management
          </h1>
          <p className="text-sm text-textMuted">
            Preview, validate, filter, and download UTF-8 JSONL datasets for downstream SFT and DPO
            workflows. (Dataset preparation only; model training happens externally.)
          </p>
        </div>
        <Button onClick={() => void handleDownload()} disabled={downloading} className="shrink-0">
          {downloading ? (
            <Loader2 className="h-4 w-4 animate-spin" />
          ) : (
            <Download className="h-4 w-4" />
          )}
          Download {format.toUpperCase()} JSONL
        </Button>
      </div>

      {/* Format selector + filters */}
      <Card>
        <CardHeader>
          <CardTitle>Format &amp; Filters</CardTitle>
          <CardDescription>
            Ties and incomplete evaluations are always excluded from SFT and DPO exports.
          </CardDescription>
        </CardHeader>
        <CardContent className="space-y-4">
          <div className="flex flex-wrap gap-2">
            {(
              [
                ['dpo', 'DPO Preference Pairs'],
                ['sft', 'SFT Completions'],
                ['metadata', 'Review Metadata'],
              ] as const
            ).map(([key, label]) => (
              <button
                key={key}
                type="button"
                onClick={() => setFormat(key)}
                className={cn(
                  'rounded-md border px-3.5 py-2 text-xs font-medium transition-colors',
                  format === key
                    ? 'border-accent bg-accent/15 text-accent'
                    : 'border-borderSubtle bg-bg text-textSecondary hover:bg-surfaceElevated'
                )}
              >
                {label}
              </button>
            ))}
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3 pt-1">
            <div className="space-y-1">
              <Label htmlFor="export-tier">Quality Tier</Label>
              <Select id="export-tier" value={tier} onChange={(e) => setTier(e.target.value as 'strict' | 'research')}>
                <option value="research">Research (labeled)</option>
                <option value="strict">Strict Training (verified only)</option>
              </Select>
            </div>
            <div className="space-y-1">
              <Label htmlFor="export-mode">Source Mode</Label>
              <Select id="export-mode" value={mode} onChange={(e) => setMode(e.target.value)}>
                <option value="all">All (Demo + Live)</option>
                <option value="DEMO">Demo Only</option>
                <option value="LIVE">Live Only</option>
                <option value="OLLAMA">Ollama Only</option>
              </Select>
            </div>
            <div className="space-y-1">
              <Label htmlFor="export-model">Model Filter</Label>
              <Input
                id="export-model"
                value={model}
                onChange={(e) => setModel(e.target.value)}
                placeholder="Any model"
              />
            </div>
            <label className="flex items-center gap-2 pt-5 text-xs text-textSecondary cursor-pointer">
              <input
                type="checkbox"
                checked={excludeFailedPreferred}
                onChange={(e) => setExcludeFailedPreferred(e.target.checked)}
                className="rounded border-borderSubtle bg-bg"
              />
              Exclude failed preferred solutions
            </label>
            {format === 'metadata' && (
              <label className="flex items-center gap-2 pt-5 text-xs text-textSecondary cursor-pointer">
                <input
                  type="checkbox"
                  checked={includeTies}
                  onChange={(e) => setIncludeTies(e.target.checked)}
                  className="rounded border-borderSubtle bg-bg"
                />
                Include ties in metadata export
              </label>
            )}
          </div>
        </CardContent>
      </Card>

      {/* Validation summary + preview */}
      {isError ? (
        <Card>
          <CardContent className="py-12 text-center space-y-3">
            <AlertTriangle className="h-7 w-7 text-red-400 mx-auto" />
            <p className="text-sm text-textPrimary">Could not load dataset preview.</p>
            <Button variant="outline" size="sm" onClick={() => void refetch()}>
              Retry
            </Button>
          </CardContent>
        </Card>
      ) : isLoading || !preview ? (
        <Skeleton className="h-72" />
      ) : (
        <div className="grid grid-cols-1 xl:grid-cols-3 gap-6">
          <Card className="xl:col-span-2">
            <CardHeader className="flex-row items-center justify-between">
              <div>
                <CardTitle>JSONL Preview</CardTitle>
                <CardDescription>
                  Showing {preview.previewLines.length} of {preview.totalRecords} record
                  {preview.totalRecords === 1 ? '' : 's'}
                  {preview.truncated ? ' (preview truncated)' : ''}
                </CardDescription>
              </div>
              <Badge variant={preview.validation.valid ? 'success' : 'danger'}>
                {preview.validation.valid ? 'Valid JSONL' : 'Validation Issues'}
              </Badge>
            </CardHeader>
            <CardContent>
              {preview.previewLines.length === 0 ? (
                <p className="py-12 text-center text-xs text-textMuted">
                  No records match the current export filters. Review evaluated tasks to build your
                  dataset.
                </p>
              ) : (
                <pre className="max-h-96 overflow-auto rounded-md border border-borderSubtle bg-bg p-4 font-mono text-[11px] leading-relaxed text-textSecondary whitespace-pre">
                  {preview.previewLines.join('\n')}
                </pre>
              )}
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>Dataset Validation</CardTitle>
              <CardDescription>Quality and integrity checks on exportable records</CardDescription>
            </CardHeader>
            <CardContent className="space-y-4 text-xs">
              <div className="flex items-center gap-2 font-medium">
                {preview.validation.valid ? (
                  <CheckCircle2 className="h-4 w-4 text-emerald-400" />
                ) : (
                  <AlertTriangle className="h-4 w-4 text-red-400" />
                )}
                <span>
                  {preview.validation.valid
                    ? 'All serialized records passed JSONL checks'
                    : `${preview.validation.invalidJsonLines} invalid JSONL line(s)`}
                </span>
              </div>
              <dl className="space-y-2 divide-y divide-borderSubtle/60">
                <div className="flex justify-between pt-2">
                  <dt className="text-textMuted">Included Records</dt>
                  <dd className="font-semibold text-textPrimary">{preview.validation.totalRecords}</dd>
                </div>
                <div className="flex justify-between pt-2">
                  <dt className="text-textMuted">Excluded Ties / Abstentions</dt>
                  <dd className="font-semibold text-textPrimary">{preview.validation.excludedTies}</dd>
                </div>
                <div className="flex justify-between pt-2">
                  <dt className="text-textMuted">Excluded Incomplete</dt>
                  <dd className="font-semibold text-textPrimary">
                    {preview.validation.excludedIncomplete}
                  </dd>
                </div>
                {(preview.validation.excludedDuplicates ?? 0) > 0 && (
                  <div className="flex justify-between pt-2">
                    <dt className="text-textMuted">Excluded Duplicates</dt>
                    <dd className="font-semibold text-textPrimary">{preview.validation.excludedDuplicates}</dd>
                  </div>
                )}
                {(preview.validation.excludedDemo ?? 0) > 0 && (
                  <div className="flex justify-between pt-2">
                    <dt className="text-textMuted">Excluded Demo (strict)</dt>
                    <dd className="font-semibold text-textPrimary">{preview.validation.excludedDemo}</dd>
                  </div>
                )}
                {(preview.validation.excludedUnverified ?? 0) > 0 && (
                  <div className="flex justify-between pt-2">
                    <dt className="text-textMuted">Excluded Unverified (strict)</dt>
                    <dd className="font-semibold text-textPrimary">{preview.validation.excludedUnverified}</dd>
                  </div>
                )}
                {preview.validation.manifestSha256 && (
                  <div className="pt-2 space-y-1">
                    <dt className="text-textMuted">Manifest SHA-256</dt>
                    <dd className="font-mono text-[10px] text-textSecondary break-all">
                      {preview.validation.manifestSha256}
                    </dd>
                  </div>
                )}
                <div className="flex justify-between pt-2">
                  <dt className="text-textMuted">Failed Preferred Solutions</dt>
                  <dd
                    className={cn(
                      'font-semibold',
                      preview.validation.failedPreferredCount > 0
                        ? 'text-amber-400'
                        : 'text-emerald-400'
                    )}
                  >
                    {preview.validation.failedPreferredCount}
                  </dd>
                </div>
              </dl>
              {preview.validation.warnings.length > 0 && (
                <div className="rounded-md border border-amber-500/30 bg-amber-500/10 p-3 space-y-1">
                  {preview.validation.warnings.map((w, i) => (
                    <p key={i} className="text-amber-200 text-[11px]">
                      • {w}
                    </p>
                  ))}
                </div>
              )}
              <div className="rounded-md border border-borderSubtle bg-bg/50 p-3 text-[11px] text-textMuted space-y-1.5">
                <p className="font-semibold text-textSecondary">Format Guide</p>
                {format === 'dpo' && (
                  <p>
                    Each line holds <code className="font-mono">prompt</code>,{' '}
                    <code className="font-mono">chosen</code>,{' '}
                    <code className="font-mono">rejected</code>, rubric scores (1–5), rationale, and
                    mode provenance.
                  </p>
                )}
                {format === 'sft' && (
                  <p>
                    Each line holds <code className="font-mono">prompt</code>,{' '}
                    <code className="font-mono">completion</code>,{' '}
                    <code className="font-mono">model</code>,{' '}
                    <code className="font-mono">executionMode</code>, and{' '}
                    <code className="font-mono">passed</code>.
                  </p>
                )}
                {format === 'metadata' && (
                  <p>
                    Exports task metadata, models, temperatures, compilation/test metrics, and
                    reviewer rubric fields without duplicating full source code.
                  </p>
                )}
              </div>
            </CardContent>
          </Card>
        </div>
      )}

      {/* Export history */}
      <Card>
        <CardHeader>
          <CardTitle>Export History</CardTitle>
          <CardDescription>Recent downloads performed in this workspace</CardDescription>
        </CardHeader>
        <CardContent className="p-0">
          {historyError ? (
            <p className="py-10 text-center text-xs text-red-500 dark:text-red-400">
              Could not load export history.
            </p>
          ) : history.length === 0 ? (
            <p className="py-10 text-center text-xs text-textMuted">No exports recorded yet.</p>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-borderSubtle bg-surfaceElevated/40 text-[11px] uppercase tracking-wider text-textMuted">
                  <tr>
                    <th className="px-5 py-3">Format</th>
                    <th className="px-4 py-3">Records</th>
                    <th className="px-4 py-3">Warnings</th>
                    <th className="px-4 py-3">Filters</th>
                    <th className="px-4 py-3">Exported By</th>
                    <th className="px-4 py-3">Timestamp</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-borderSubtle/60">
                  {history.map((item) => (
                    <tr key={item.id}>
                      <td className="px-5 py-3 font-mono font-medium text-textPrimary uppercase">
                        {item.format}
                      </td>
                      <td className="px-4 py-3">{item.recordCount}</td>
                      <td className="px-4 py-3">{item.warningsCount}</td>
                      <td className="px-4 py-3 text-textMuted">{item.filtersSummary || 'None'}</td>
                      <td className="px-4 py-3 text-textSecondary">@{item.exportedByUsername}</td>
                      <td className="px-4 py-3 text-textMuted whitespace-nowrap">
                        {formatDateTime(item.createdAt)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </CardContent>
      </Card>
    </div>
  );
}
