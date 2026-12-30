import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { CheckCircle2, Loader2, Server, ShieldAlert } from 'lucide-react';
import { api } from '@/lib/api';
import { useAuth } from '@/context/AuthContext';
import { useTheme } from '@/lib/theme';
import { Button } from '@/components/ui/Button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/Card';
import { Input, Label, Select } from '@/components/ui/Input';
import { Badge, ModeBadge } from '@/components/ui/Badge';
import { useToast } from '@/components/ui/Toast';

export function SettingsPage() {
  const { user, refreshUser } = useAuth();
  const { theme, setTheme } = useTheme();
  const toast = useToast();

  const { data: status } = useQuery({
    queryKey: ['system-status'],
    queryFn: ({ signal }) => api.systemStatus(signal),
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
