import { loader } from '@monaco-editor/react';
import * as monaco from 'monaco-editor/esm/vs/editor/editor.api';
import 'monaco-editor/esm/vs/basic-languages/java/java.contribution';
import EditorWorker from 'monaco-editor/esm/vs/editor/editor.worker?worker';

// Configure Monaco locally with zero CDN requests so CSP stays strict and offline mode works.
const globalWithMonaco = globalThis as typeof globalThis & {
  MonacoEnvironment?: { getWorker: () => Worker };
};
if (!globalWithMonaco.MonacoEnvironment) {
  globalWithMonaco.MonacoEnvironment = {
    getWorker: () => new EditorWorker(),
  };
}

loader.config({ monaco });

export { monaco };
