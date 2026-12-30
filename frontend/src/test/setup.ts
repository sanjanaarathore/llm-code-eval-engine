import '@testing-library/jest-dom/vitest';
import { afterEach, vi } from 'vitest';
import { cleanup } from '@testing-library/react';
import React from 'react';

afterEach(() => {
  cleanup();
});

// Polyfill localStorage cleanly for Node 26 + jsdom compatibility.
const storageMap = new Map<string, string>();
const memoryStorage: Storage = {
  get length() {
    return storageMap.size;
  },
  clear: () => storageMap.clear(),
  getItem: (key: string) => storageMap.get(key) ?? null,
  key: (index: number) => Array.from(storageMap.keys())[index] ?? null,
  removeItem: (key: string) => {
    storageMap.delete(key);
  },
  setItem: (key: string, value: string) => {
    storageMap.set(key, String(value));
  },
};
Object.defineProperty(globalThis, 'localStorage', { value: memoryStorage, writable: true });
if (typeof window !== 'undefined') {
  Object.defineProperty(window, 'localStorage', { value: memoryStorage, writable: true });
}

// Provide lightweight deterministic stubs for Monaco Editor in jsdom unit tests.
vi.mock('@/lib/monacoSetup', () => ({ monaco: {} }));
vi.mock('monaco-editor/esm/vs/editor/editor.api', () => ({}));
vi.mock('monaco-editor/esm/vs/basic-languages/java/java.contribution', () => ({}));
vi.mock('monaco-editor/esm/vs/editor/editor.worker?worker', () => ({ default: class {} }));
vi.mock('@monaco-editor/react', () => ({
  loader: {
    config: () => {},
  },
  default: ({ value }: { value?: string }) =>
    React.createElement('pre', { 'data-testid': 'monaco-editor' }, value ?? ''),
  DiffEditor: ({ original, modified }: { original?: string; modified?: string }) =>
    React.createElement(
      'div',
      { 'data-testid': 'monaco-diff-editor' },
      React.createElement('pre', { 'data-testid': 'diff-original' }, original ?? ''),
      React.createElement('pre', { 'data-testid': 'diff-modified' }, modified ?? '')
    ),
}));

if (!window.matchMedia) {
  Object.defineProperty(window, 'matchMedia', {
    writable: true,
    value: (query: string) => ({
      matches: query.includes('dark'),
      media: query,
      onchange: null,
      addListener: () => {},
      removeListener: () => {},
      addEventListener: () => {},
      removeEventListener: () => {},
      dispatchEvent: () => false,
    }),
  });
}

if (!globalThis.ResizeObserver) {
  globalThis.ResizeObserver = class ResizeObserver {
    observe() {}
    unobserve() {}
    disconnect() {}
  };
}
