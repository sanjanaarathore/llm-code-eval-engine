import { DiffEditor } from '@monaco-editor/react';
import '@/lib/monacoSetup';
import { useTheme } from '@/lib/theme';

export function CodeDiffViewer({
  codeA,
  codeB,
  labelA = 'Solution A',
  labelB = 'Solution B',
}: {
  codeA: string;
  codeB: string;
  labelA?: string;
  labelB?: string;
}) {
  const { theme } = useTheme();
  return (
    <div className="rounded-lg border border-borderSubtle bg-surface overflow-hidden">
      <div className="flex items-center justify-between border-b border-borderSubtle bg-surfaceElevated/60 px-4 py-2 text-xs text-textSecondary">
        <span className="font-medium">
          Diff: {labelA} → {labelB}
        </span>
        <span className="text-[11px] text-textMuted">Side-by-side inline changes</span>
      </div>
      <div className="h-[440px] w-full">
        <DiffEditor
          height="100%"
          language="java"
          theme={theme === 'dark' ? 'vs-dark' : 'vs'}
          original={codeA || ''}
          modified={codeB || ''}
          options={{
            readOnly: true,
            renderSideBySide: true,
            minimap: { enabled: false },
            fontSize: 13,
            fontFamily: 'JetBrains Mono, Fira Code, ui-monospace, monospace',
            scrollBeyondLastLine: false,
            automaticLayout: true,
          }}
        />
      </div>
    </div>
  );
}
