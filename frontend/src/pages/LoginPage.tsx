import React, { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { Code2, Eye, EyeOff, Loader2, ShieldCheck } from 'lucide-react';
import { useAuth } from '@/context/AuthContext';
import { api, ApiError, IS_STATIC_DEMO } from '@/lib/api';
import { Button } from '@/components/ui/Button';
import { Input, Label } from '@/components/ui/Input';
import { Card, CardContent } from '@/components/ui/Card';
import { ModeBadge } from '@/components/ui/Badge';

export function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const from = (location.state as { from?: string } | null)?.from ?? '/';

  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const { data: status } = useQuery({
    queryKey: ['system-status'],
    queryFn: ({ signal }) => api.systemStatus(signal),
    staleTime: 60_000,
  });

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    if (!username.trim() || !password) {
      setError('Username and password are required.');
      return;
    }
    setSubmitting(true);
    try {
      await login(username.trim(), password);
      navigate(from, { replace: true });
    } catch (err) {
      if (err instanceof ApiError) {
        setError(err.message);
      } else {
        setError('Unable to reach the server. Please try again.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="min-h-screen flex items-center justify-center bg-bg px-4 py-12">
      <div className="w-full max-w-md space-y-6">
        <div className="flex flex-col items-center text-center space-y-2">
          <div className="flex h-11 w-11 items-center justify-center rounded-xl border border-accent/30 bg-accent/10 text-accent">
            <Code2 className="h-6 w-6" />
          </div>
          <h1 className="text-xl font-semibold tracking-tight text-textPrimary">
            CodeBench AI
          </h1>
          <p className="text-sm text-textMuted max-w-sm">
            LLM Code Evaluation Engine — compare solutions, run isolated tests, complete blind reviews, and export SFT/DPO datasets.
          </p>
          {status && <ModeBadge mode={status.executionMode} />}
        </div>

        <Card>
          <CardContent className="pt-6 space-y-5">
            {IS_STATIC_DEMO ? (
              <div className="space-y-4">
                <div className="rounded-md border border-amber-500/35 bg-amber-500/10 p-4 text-xs text-amber-800 dark:text-amber-200 space-y-2">
                  <p className="font-semibold flex items-center gap-1.5 text-sm">
                    <ShieldCheck className="h-4 w-4 text-amber-600 dark:text-amber-400 shrink-0" />
                    Static Browser Preview
                  </p>
                  <p className="leading-relaxed">
                    This GitHub Pages preview stores labeled sample records in browser{' '}
                    <code className="font-mono">localStorage</code> only. No passwords are collected,
                    no LLM calls run, and Java code is <strong>not executed in the browser</strong>.
                  </p>
                </div>
                <Button
                  type="button"
                  className="w-full"
                  disabled={submitting}
                  onClick={() => {
                    setSubmitting(true);
                    void login('demo-visitor', 'static-demo')
                      .then(() => navigate(from, { replace: true }))
                      .finally(() => setSubmitting(false));
                  }}
                >
                  {submitting && <Loader2 className="h-4 w-4 animate-spin" />}
                  Enter Static Preview
                </Button>
                <p className="text-center text-[11px] text-textMuted">
                  Want real <code className="font-mono">qwen2.5-coder:3b</code> generation and isolated execution? Run{' '}
                  <code className="font-mono">.\scripts\start-local-ai.ps1</code> locally.
                </p>
              </div>
            ) : (
            <form onSubmit={handleSubmit} className="space-y-4" noValidate>
              {error && (
                <div
                  role="alert"
                  className="rounded-md border border-red-500/40 bg-red-500/10 px-3 py-2 text-xs text-red-400"
                >
                  {error}
                </div>
              )}

              <div className="space-y-1.5">
                <Label htmlFor="login-username">Username or Email</Label>
                <Input
                  id="login-username"
                  name="username"
                  autoComplete="username"
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  placeholder="Enter your username"
                  disabled={submitting}
                  required
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="login-password">Password</Label>
                <div className="relative">
                  <Input
                    id="login-password"
                    name="password"
                    type={showPassword ? 'text' : 'password'}
                    autoComplete="current-password"
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    placeholder="Enter your password"
                    disabled={submitting}
                    className="pr-10"
                    required
                  />
                  <button
                    type="button"
                    onClick={() => setShowPassword((prev) => !prev)}
                    aria-label={showPassword ? 'Hide password' : 'Show password'}
                    className="absolute right-2.5 top-1/2 -translate-y-1/2 text-textMuted hover:text-textPrimary"
                  >
                    {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                  </button>
                </div>
              </div>

              <Button type="submit" className="w-full" disabled={submitting}>
                {submitting && <Loader2 className="h-4 w-4 animate-spin" />}
                Sign In
              </Button>
            </form>
            )}

            {!IS_STATIC_DEMO && status?.demoSeedEnabled && (
              <div className="rounded-md border border-borderSubtle bg-surfaceElevated/60 p-3 text-xs text-textSecondary space-y-1">
                <p className="font-medium text-textPrimary flex items-center gap-1.5">
                  <ShieldCheck className="h-3.5 w-3.5 text-amber-400" />
                  Local Demo Workspace Enabled
                </p>
                <p className="text-textMuted">
                  Create a new account below or sign in using the seeded demo username configured
                  in your local <code className="font-mono">.env</code> file.
                </p>
              </div>
            )}

            {!IS_STATIC_DEMO && (
              <p className="text-center text-xs text-textMuted">
                Don&apos;t have an account?{' '}
                <Link to="/register" className="font-medium text-accent hover:underline">
                  Create account
                </Link>
              </p>
            )}
          </CardContent>
        </Card>
      </div>
    </div>
  );
}
