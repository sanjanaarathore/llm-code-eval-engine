import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, Loader2, RefreshCw, Server, ShieldAlert, Zap } from 'lucide-react';
import { api, IS_STATIC_DEMO } from '@/lib/api';
import { useAuth } from '@/context/AuthContext';
import { useTheme } from '@/lib/theme';
import type { OllamaConnectionCheck } from '@/lib/types';
import { Button } from '@/components/ui/Button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/Card';
import { Input, Label, Select } from '@/components/ui/Input';
import { Badge, ModeBadge } from '@/components/ui/Badge';
import { useToast } from '@/components/ui/Toast';

export function SettingsPage() {
  const { user, refreshUser } = useAuth();
  const { theme, setTheme } = useTheme();
  const queryClient = useQueryClient();
  const toast = useToast();

  const { data: status } = useQuery({
    queryKey: ['system-status'],
    queryFn: ({ signal }) => api.systemStatus(signal),
  });
  const { data: providers = [] } = useQuery({
    queryKey: ['providers'],
    queryFn: ({ signal }) => api.providers(signal),
  });

  const [lastOllamaCheck, setLastOllamaCheck] = useState<OllamaConnectionCheck | null>(null);
  const discoverMutation = useMutation({
    mutationFn: () => api.discoverOllama(),
    onSuccess: (res) => {
      setLastOllamaCheck(res);
      void queryClient.invalidateQueries({ queryKey: ['system-status'] });
      void queryClient.invalidateQueries({ queryKey: ['providers'] });
      if (res.serviceReachable && res.modelInstalled) toast.success('Ollama model found', res.message);
      else toast.info('Ollama check complete', res.message);
    },
    onError: (err) => toast.error('Discovery failed', err instanceof Error ? err.message : undefined),
  });
  const smokeMutation = useMutation({
    mutationFn: () => api.testOllamaInference(),
    onSuccess: (res) => {
      setLastOllamaCheck(res);
      void queryClient.invalidateQueries({ queryKey: ['system-status'] });
      void queryClient.invalidateQueries({ queryKey: ['providers'] });
      if (res.inferenceSucceeded) toast.success('Local inference verified', res.message);
      else toast.error('Inference check failed', res.message);
    },
    onError: (err) => toast.error('Inference check failed', err instanceof Error ? err.message : undefined),
  });

  const [displayName, setDisplayName] = useState(user?.displayName ?? '');
  const [defaultModelA, setDefaultModelA] = useState(user?.defaultModelA ?? '');
  const [defaultModelB, setDefaultModelB] = useState(user?.defaultModelB ?? '');
  const [defaultTempA, setDefaultTempA] = useState(user?.defaultTemperatureA ?? 0.2);
  const [defaultTempB, setDefaultTempB] = useState(user?.defaultTemperatureB ?? 0.8);
  const [saving, setSaving] = useState(false);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      await api.updatePreferences({
        displayName: displayName.trim() || undefined,
        preferredTheme: theme,
        defaultModelA: defaultModelA.trim() || undefined,
        defaultModelB: defaultModelB.trim() || undefined,
        defaultTemperatureA: defaultTempA,
        defaultTemperatureB: defaultTempB,
      });
      await refreshUser();
      toast.success('Preferences saved');
    } catch (err) {
      toast.error('Save failed', err instanceof Error ? err.message : undefined);
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-6 max-w-4xl">
      <div>
        <h1 className="text-xl font-semibold tracking-tight text-textPrimary">Settings</h1>
        <p className="text-sm text-textMuted">
          Manage your profile, theme, default evaluation parameters, and inspect backend runtime
          status.
        </p>
      </div>

      {/* System status */}
      <Card>
        <CardHeader>
          <CardTitle className="flex items-center gap-2">
            <Server className="h-4 w-4 text-accent" />
            Runtime &amp; Connectivity Status
          </CardTitle>
          <CardDescription>
            Read-only status from the backend. Secrets and server credentials are never exposed.
          </CardDescription>
        </CardHeader>
        <CardContent className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-xs">
          <div className="rounded-md border border-borderSubtle bg-bg/50 p-3.5 space-y-1.5">
            <p className="text-textMuted">Backend Mode</p>
            <div>{status ? <ModeBadge mode={status.executionMode} /> : 'Checking...'}</div>
          </div>
          <div className="rounded-md border border-borderSubtle bg-bg/50 p-3.5 space-y-1.5">
            <p className="text-textMuted">Isolated Execution Worker</p>
            {status ? (
              <div className="space-y-1">
                <Badge variant={status.sandboxAvailable ? 'success' : 'danger'}>
                  {status.sandboxAvailable ? (
                    <CheckCircle2 className="h-3 w-3" />
                  ) : (
                    <ShieldAlert className="h-3 w-3" />
                  )}
                  {status.sandboxMode} ({status.sandboxAvailable ? 'Available' : 'Unavailable'})
                </Badge>
                <p className="text-[11px] text-textMuted">{status.sandboxMessage}</p>
              </div>
            ) : (
              'Checking...'
            )}
          </div>
          <div className="rounded-md border border-borderSubtle bg-bg/50 p-3.5 space-y-1">
            <p className="text-textMuted">Database Engine</p>
            <p className="font-mono text-textPrimary">{status?.databaseType ?? '—'}</p>
          </div>
          <div className="rounded-md border border-borderSubtle bg-bg/50 p-3.5 space-y-1">
            <p className="text-textMuted">Timeouts &amp; Version</p>
            <p className="font-mono text-textPrimary">
              Compile {status?.compileTimeoutSeconds ?? 5}s / Run {status?.execTimeoutSeconds ?? 5}s
              · v{status?.appVersion ?? '—'}
            </p>
          </div>
          {status?.outputComparisonPolicy && (
            <div className="sm:col-span-2 rounded-md border border-borderSubtle bg-bg/50 p-3.5 space-y-1">
              <p className="text-textMuted">Output Comparison Policy</p>
              <p className="text-textSecondary">{status.outputComparisonPolicy}</p>
            </div>
          )}
          <div className="sm:col-span-2 rounded-md border border-borderSubtle bg-bg/50 p-3.5 space-y-2.5">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <p className="font-medium text-textPrimary">Local Ollama Discovery &amp; Readiness Check</p>
                <p className="text-[11px] text-textMuted">
                  Checks service reachability, installed model tag, and an explicit tiny local generation check. Never triggers paid cloud calls.
                </p>
              </div>
              <div className="flex items-center gap-2 shrink-0">
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={IS_STATIC_DEMO || discoverMutation.isPending}
                  onClick={() => discoverMutation.mutate()}
                >
                  {discoverMutation.isPending ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : <RefreshCw className="h-3.5 w-3.5" />}
                  Refresh Models
                </Button>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={IS_STATIC_DEMO || smokeMutation.isPending || status?.executionMode !== 'OLLAMA'}
                  onClick={() => smokeMutation.mutate()}
                >
                  {smokeMutation.isPending ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : <Zap className="h-3.5 w-3.5" />}
                  Test Inference
                </Button>
              </div>
            </div>
            <div className="flex flex-wrap gap-2">
              <Badge variant={(lastOllamaCheck?.serviceReachable ?? status?.ollamaReachable) ? 'success' : 'default'}>
                Reachable: {(lastOllamaCheck?.serviceReachable ?? status?.ollamaReachable) ? 'Yes' : 'Not checked / No'}
              </Badge>
              <Badge variant={(lastOllamaCheck?.modelInstalled ?? status?.ollamaModelInstalled) ? 'success' : 'default'}>
                Model Installed: {(lastOllamaCheck?.modelInstalled ?? status?.ollamaModelInstalled) ? 'Yes' : 'Not checked / No'}
              </Badge>
              <Badge variant={(lastOllamaCheck?.inferenceSucceeded ?? status?.ollamaInferenceVerified) ? 'success' : 'default'}>
                Inference Verified: {(lastOllamaCheck?.inferenceSucceeded ?? status?.ollamaInferenceVerified) ? 'Yes' : 'Not verified'}
              </Badge>
            </div>
            {lastOllamaCheck && (
              <p className="text-[11px] text-textSecondary">
                {lastOllamaCheck.message}{' '}
                <span className="text-textMuted">
                  (checked {new Date(lastOllamaCheck.checkedAt).toLocaleTimeString()})
                  {lastOllamaCheck.modelDigest ? ` · digest ${lastOllamaCheck.modelDigest.slice(0, 12)}` : ''}
                </span>
              </p>
            )}
          </div>
        </CardContent>
      </Card>

      {/* Server-controlled Provider Registry */}
      <Card>
        <CardHeader>
          <CardTitle>Provider Registry (Server-Controlled)</CardTitle>
          <CardDescription>
            Cloud providers are disabled and marked unverified until explicitly configured server-side via environment variables. No credentials are exposed to the browser.
          </CardDescription>
        </CardHeader>
        <CardContent className="p-0">
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-borderSubtle bg-surfaceElevated/40 text-[11px] uppercase tracking-wider text-textMuted">
                <tr>
                  <th className="px-4 py-2.5">Provider</th>
                  <th className="px-4 py-2.5">Protocol</th>
                  <th className="px-4 py-2.5">Status</th>
                  <th className="px-4 py-2.5">Notes</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-borderSubtle/60">
                {providers.map((p) => (
                  <tr key={p.id}>
                    <td className="px-4 py-2.5 font-medium text-textPrimary whitespace-nowrap">{p.displayName}</td>
                    <td className="px-4 py-2.5 font-mono text-[11px] text-textMuted">{p.protocol}</td>
                    <td className="px-4 py-2.5 space-x-1 whitespace-nowrap">
                      <Badge variant={p.enabled ? 'success' : 'default'}>{p.enabled ? 'Active' : 'Disabled'}</Badge>
                      <Badge variant={p.verified ? 'success' : 'warning'}>{p.verified ? 'Verified' : 'Unverified'}</Badge>
                    </td>
                    <td className="px-4 py-2.5 text-[11px] text-textSecondary">{p.notes}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </CardContent>
      </Card>

      {/* Profile & Preferences */}
      <Card>
        <CardHeader>
          <CardTitle>Profile &amp; Evaluation Defaults</CardTitle>
          <CardDescription>
            Signed in as <span className="font-mono">@{user?.username}</span> ({user?.email}) ·
            Role: {user?.role}
          </CardDescription>
        </CardHeader>
        <CardContent>
          <form onSubmit={handleSave} className="space-y-4">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div className="space-y-1.5">
                <Label htmlFor="pref-name">Display Name</Label>
                <Input
                  id="pref-name"
                  value={displayName}
                  onChange={(e) => setDisplayName(e.target.value)}
                />
              </div>
              <div className="space-y-1.5">
                <Label htmlFor="pref-theme">Theme</Label>
                <Select
                  id="pref-theme"
                  value={theme}
                  onChange={(e) => setTheme(e.target.value as 'dark' | 'light')}
                >
                  <option value="dark">Dark (Default)</option>
                  <option value="light">Light</option>
                </Select>
              </div>
              <div className="space-y-1.5">
                <Label htmlFor="pref-model-a">Default Model A</Label>
                <Input
                  id="pref-model-a"
                  value={defaultModelA}
                  onChange={(e) => setDefaultModelA(e.target.value)}
                  placeholder={status?.defaultModelA}
                />
              </div>
              <div className="space-y-1.5">
                <Label htmlFor="pref-model-b">Default Model B</Label>
                <Input
                  id="pref-model-b"
                  value={defaultModelB}
                  onChange={(e) => setDefaultModelB(e.target.value)}
                  placeholder={status?.defaultModelB}
                />
              </div>
              <div className="space-y-1.5">
                <Label htmlFor="pref-temp-a">Default Temperature A</Label>
                <Input
                  id="pref-temp-a"
                  type="number"
                  min={0}
                  max={2}
                  step={0.1}
                  value={defaultTempA}
                  onChange={(e) => setDefaultTempA(Number(e.target.value))}
                />
              </div>
              <div className="space-y-1.5">
                <Label htmlFor="pref-temp-b">Default Temperature B</Label>
                <Input
                  id="pref-temp-b"
                  type="number"
                  min={0}
                  max={2}
                  step={0.1}
                  value={defaultTempB}
                  onChange={(e) => setDefaultTempB(Number(e.target.value))}
                />
              </div>
            </div>
            <div className="flex justify-end">
              <Button type="submit" disabled={saving}>
                {saving && <Loader2 className="h-4 w-4 animate-spin" />}
                Save Preferences
              </Button>
            </div>
          </form>
        </CardContent>
      </Card>
    </div>
  );
}
