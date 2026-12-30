import { useState } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  BarChart3,
  CheckSquare,
  ChevronLeft,
  ChevronRight,
  Code2,
  Database,
  History,
  LayoutDashboard,
  LogOut,
  Menu,
  Moon,
  PlusSquare,
  Settings,
  Sun,
  X,
} from 'lucide-react';
import { api, IS_STATIC_DEMO } from '@/lib/api';
import { resetStaticPreviewState } from '@/lib/staticDemoApi';
import { useAuth } from '@/context/AuthContext';
import { useTheme } from '@/lib/theme';
import { cn } from '@/lib/utils';
import { ModeBadge } from '@/components/ui/Badge';
import { useToast } from '@/components/ui/Toast';

const NAV_ITEMS = [
  { to: '/', label: 'Dashboard', icon: LayoutDashboard, end: true },
  { to: '/evals/new', label: 'New Evaluation', icon: PlusSquare },
  { to: '/reviews', label: 'Review Queue', icon: CheckSquare },
  { to: '/history', label: 'History', icon: History },
  { to: '/analytics', label: 'Analytics', icon: BarChart3 },
  { to: '/datasets', label: 'Datasets', icon: Database },
  { to: '/settings', label: 'Settings', icon: Settings },
];

export function AppShell() {
  const { user, logout } = useAuth();
  const { theme, toggleTheme } = useTheme();
  const navigate = useNavigate();
  const toast = useToast();
  const [collapsed, setCollapsed] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);

  const { data: status } = useQuery({
    queryKey: ['system-status'],
    queryFn: ({ signal }) => api.systemStatus(signal),
    staleTime: 30_000,
  });

  const handleLogout = async () => {
    await logout();
    toast.info('Signed out', 'Your session has been cleared.');
    navigate('/login');
  };

  const navContent = (isMobile = false) => (
    <div className="flex h-full flex-col">
      <div
        className={cn(
          'flex h-14 items-center border-b border-borderSubtle px-4',
          collapsed && !isMobile ? 'justify-center px-2' : 'justify-between'
        )}
      >
        <NavLink
          to="/"
          onClick={() => setMobileOpen(false)}
          className="flex items-center gap-2.5 min-w-0"
        >
          <div className="flex h-7 w-7 shrink-0 items-center justify-center rounded-md bg-accent/15 border border-accent/30 text-accent">
            <Code2 className="h-4 w-4" />
          </div>
          {(!collapsed || isMobile) && (
            <div className="min-w-0">
              <p className="truncate text-sm font-semibold tracking-tight text-textPrimary">
                CodeBench AI
              </p>
              <p className="truncate text-[10px] text-textMuted">LLM Code Eval Engine</p>
            </div>
          )}
        </NavLink>
        {isMobile && (
          <button
            onClick={() => setMobileOpen(false)}
            aria-label="Close navigation menu"
            className="text-textMuted hover:text-textPrimary"
          >
            <X className="h-5 w-5" />
          </button>
        )}
      </div>

      <nav className="flex-1 space-y-1 p-2.5 overflow-y-auto" aria-label="Main navigation">
        {NAV_ITEMS.map(({ to, label, icon: Icon, end }) => (
          <NavLink
            key={to}
            to={to}
            end={end}
            onClick={() => setMobileOpen(false)}
            aria-label={collapsed && !isMobile ? label : undefined}
            className={({ isActive }) =>
              cn(
                'flex items-center gap-3 rounded-md px-3 py-2 text-sm font-medium transition-colors',
                collapsed && !isMobile && 'justify-center px-2',
                isActive
                  ? 'bg-accent/10 text-accent border border-accent/25'
                  : 'text-textSecondary hover:bg-surfaceElevated hover:text-textPrimary border border-transparent'
              )
            }
            title={collapsed && !isMobile ? label : undefined}
          >
            <Icon className="h-4 w-4 shrink-0" />
            {(!collapsed || isMobile) && <span className="truncate">{label}</span>}
          </NavLink>
        ))}
      </nav>

      <div className="border-t border-borderSubtle p-3 space-y-2">
        {(!collapsed || isMobile) && user && (
          <div className="rounded-md bg-surfaceElevated/70 px-3 py-2 border border-borderSubtle/60">
            <p className="truncate text-xs font-medium text-textPrimary">{user.displayName}</p>
            <p className="truncate text-[11px] text-textMuted">
              @{user.username} · {user.role}
            </p>
          </div>
        )}
        <div className="flex items-center justify-between gap-1">
          {!isMobile && (
            <button
              onClick={() => setCollapsed((prev) => !prev)}
              aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
              className="flex h-8 flex-1 items-center justify-center rounded-md text-textMuted hover:bg-surfaceElevated hover:text-textPrimary transition-colors"
            >
              {collapsed ? (
                <ChevronRight className="h-4 w-4" />
              ) : (
                <ChevronLeft className="h-4 w-4" />
              )}
            </button>
          )}
          <button
            onClick={handleLogout}
            aria-label="Sign out"
            title="Sign out"
            className="flex h-8 flex-1 items-center justify-center gap-1.5 rounded-md text-xs text-textMuted hover:bg-red-500/10 hover:text-red-400 transition-colors"
          >
            <LogOut className="h-3.5 w-3.5" />
            {(!collapsed || isMobile) && <span>Sign out</span>}
          </button>
        </div>
      </div>
    </div>
  );

  return (
    <div className="flex min-h-screen bg-bg text-textPrimary">
      {/* Desktop sidebar */}
      <aside
        className={cn(
          'hidden lg:flex shrink-0 flex-col border-r border-borderSubtle bg-surface transition-[width] duration-150 sticky top-0 h-screen',
          collapsed ? 'w-16' : 'w-60'
        )}
      >
        {navContent(false)}
      </aside>

      {/* Mobile drawer */}
      {mobileOpen && (
        <div className="fixed inset-0 z-40 lg:hidden flex">
          <div
            className="fixed inset-0 bg-black/60"
            onClick={() => setMobileOpen(false)}
            aria-hidden="true"
          />
          <aside
            role="dialog"
            aria-modal="true"
            aria-label="Navigation menu"
            className="relative z-50 w-64 max-w-[85vw] bg-surface border-r border-borderSubtle"
          >
            {navContent(true)}
          </aside>
        </div>
      )}

      {/* Main area */}
      <div className="flex flex-1 flex-col min-w-0">
        <header className="sticky top-0 z-20 flex h-14 items-center justify-between gap-4 border-b border-borderSubtle bg-surface/95 backdrop-blur px-4 sm:px-6">
          <div className="flex items-center gap-3 min-w-0">
            <button
              onClick={() => setMobileOpen(true)}
              aria-label="Open navigation menu"
              className="lg:hidden rounded-md p-1.5 text-textSecondary hover:bg-surfaceElevated"
            >
              <Menu className="h-5 w-5" />
            </button>
            <span className="hidden sm:inline text-xs font-medium text-textMuted truncate">
              Java Code Generation · Human Preference Evaluation
            </span>
          </div>

          <div className="flex items-center gap-2.5 shrink-0">
            {status && <ModeBadge mode={status.executionMode} />}
            {status && !status.sandboxAvailable && (
              <span className="hidden md:inline-flex items-center rounded-full border border-red-500/30 bg-red-500/10 px-2.5 py-0.5 text-[11px] font-medium text-red-400">
                Sandbox Offline
              </span>
            )}
            <button
              onClick={toggleTheme}
              aria-label={`Switch to ${theme === 'dark' ? 'light' : 'dark'} theme`}
              className="flex h-8 w-8 items-center justify-center rounded-md border border-borderSubtle text-textSecondary hover:bg-surfaceElevated hover:text-textPrimary transition-colors"
            >
              {theme === 'dark' ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
            </button>
          </div>
        </header>

        {IS_STATIC_DEMO && (
          <div className="border-b border-amber-500/30 bg-amber-500/10 px-4 sm:px-6 py-2 text-xs text-amber-800 dark:text-amber-200 flex flex-wrap items-center justify-between gap-2">
            <span>
              <strong>Static Browser Preview:</strong> Stored in browser{' '}
              <code className="font-mono">localStorage</code> only — Java code is <strong>not compiled or executed</strong> in the browser.
            </span>
            <div className="flex items-center gap-3 shrink-0">
              <button
                type="button"
                onClick={() => {
                  resetStaticPreviewState();
                  window.location.reload();
                }}
                className="font-medium underline hover:opacity-80 whitespace-nowrap"
              >
                Reset preview data
              </button>
              <a
                href="https://github.com/sanjanaarathore/llm-code-eval-engine#quick-start-local-ai-qwen25-coder3b"
                target="_blank"
                rel="noreferrer"
                className="font-medium underline hover:opacity-80 whitespace-nowrap"
              >
                Run local Qwen 3B →
              </a>
            </div>
          </div>
        )}

        <main className="flex-1 p-4 sm:p-6 max-w-[1600px] w-full mx-auto min-w-0">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
