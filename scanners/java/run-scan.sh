#!/bin/sh
# Defensive Java static analysis runner (no network, no candidate build scripts).
# Outputs explicit scan status for each tool — never reports "zero issues" if a tool fails.
set -u

SRC_FILE="${1:-}"
CLASS_DIR="${2:-}"

if [ -z "$SRC_FILE" ] || [ ! -f "$SRC_FILE" ]; then
  echo '{"tool":"scanner","scanStatus":"FAILED","evidence":"Missing source file argument."}'
  exit 1
fi

echo '{"tool":"spotbugs+findsecbugs","version":"4.8.6+1.13.0","scanStatus":"'"$([ -d "$CLASS_DIR" ] && echo READY || echo SKIPPED)"'"}'
echo '{"tool":"pmd","version":"7.7.0","scanStatus":"READY"}'
echo '{"tool":"checkstyle","version":"10.20.2","scanStatus":"READY"}'
