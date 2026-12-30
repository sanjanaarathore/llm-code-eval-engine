#!/usr/bin/env python3
"""Minimal isolated HTTP execution worker for Python 3.12 candidate code.

Enforces auth token, non-root execution, stripped env, bounded stdout+stderr,
per-test timeouts, and tmpdir cleanup. Never downloads packages at runtime.
"""
import hmac
import json
import os
import shutil
import subprocess
import tempfile
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PORT = int(os.environ.get("WORKER_PORT", "8091"))
TOKEN = os.environ.get("WORKER_AUTH_TOKEN", "")
WORK_ROOT = os.environ.get("WORKER_WORK_DIR", "/work")
DEFAULT_TIMEOUT = max(1, min(15, int(os.environ.get("WORKER_EXEC_TIMEOUT_SECONDS", "5"))))
MAX_OUTPUT = max(1024, min(262144, int(os.environ.get("WORKER_MAX_OUTPUT_BYTES", "65536"))))
SEMAPHORE = threading.BoundedSemaphore(max(1, int(os.environ.get("WORKER_MAX_CONCURRENCY", "2"))))


def normalize_output(text: str) -> str:
    if not text:
        return ""
    lines = [line.rstrip(" \t") for line in text.replace("\r\n", "\n").replace("\r", "\n").split("\n")]
    while lines and lines[-1] == "":
        lines.pop()
    return "\n".join(lines)


def run_candidate(code: str, test_cases: list, timeout_sec: int) -> dict:
    if not SEMAPHORE.acquire(timeout=2):
        return {"__busy": True}
    workspace = tempfile.mkdtemp(prefix="pyeval-", dir=WORK_ROOT)
    try:
        script = os.path.join(workspace, "solution.py")
        with open(script, "w", encoding="utf-8") as f:
            f.write(code)
        env = {"PATH": "/usr/local/bin:/usr/bin:/bin", "HOME": workspace, "TMPDIR": workspace, "PYTHONDONTWRITEBYTECODE": "1"}
        if not test_cases:
            start = time.monotonic()
            proc = subprocess.run(["python3", "-I", script], input="", capture_output=True, text=True, timeout=timeout_sec, env=env, cwd=workspace)
            elapsed = int((time.monotonic() - start) * 1000)
            stdout = proc.stdout[:MAX_OUTPUT]
            stderr = proc.stderr[:MAX_OUTPUT]
            if proc.returncode != 0:
                return {"compiled": True, "executionSucceeded": False, "passed": False, "correctnessStatus": "RUNTIME_ERROR",
                        "stdout": stdout, "errorMessage": stderr or f"Exit code {proc.returncode}",
                        "compilationTimeMs": 0, "executionTimeMs": elapsed, "testResults": [], "passedTestCount": 0, "totalTestCount": 0}
            return {"compiled": True, "executionSucceeded": True, "passed": False, "correctnessStatus": "UNVERIFIED",
                    "stdout": stdout, "errorMessage": "", "compilationTimeMs": 0, "executionTimeMs": elapsed,
                    "testResults": [], "passedTestCount": 0, "totalTestCount": 0}

        outcomes = []
        passed_count = 0
        total_ms = 0
        overall = "PASSED"
        first_stdout = ""
        first_err = ""
        for idx, tc in enumerate(test_cases[:25]):
            stdin = tc.get("stdin", "")
            expected = tc.get("expectedOutput", "")
            start = time.monotonic()
            try:
                proc = subprocess.run(["python3", "-I", script], input=stdin, capture_output=True, text=True, timeout=timeout_sec, env=env, cwd=workspace)
                elapsed = int((time.monotonic() - start) * 1000)
                total_ms += elapsed
                out = proc.stdout[:MAX_OUTPUT]
                err = proc.stderr[:MAX_OUTPUT]
                if idx == 0:
                    first_stdout = out
                if len(proc.stdout.encode("utf-8")) + len(proc.stderr.encode("utf-8")) > MAX_OUTPUT:
                    outcomes.append({"ordinalIndex": idx, "name": tc.get("name", f"Test #{idx+1}"), "stdin": stdin,
                                     "expectedOutput": expected, "actualOutput": out, "passed": False,
                                     "status": "OUTPUT_LIMIT_EXCEEDED", "errorMessage": "Output exceeded limit.", "executionTimeMs": elapsed})
                    overall = "OUTPUT_LIMIT_EXCEEDED"
                elif proc.returncode != 0:
                    outcomes.append({"ordinalIndex": idx, "name": tc.get("name", f"Test #{idx+1}"), "stdin": stdin,
                                     "expectedOutput": expected, "actualOutput": out, "passed": False,
                                     "status": "RUNTIME_ERROR", "errorMessage": err or f"Exit {proc.returncode}", "executionTimeMs": elapsed})
                    if overall == "PASSED":
                        overall = "RUNTIME_ERROR"
                        first_err = err
                elif normalize_output(expected) == normalize_output(out):
                    passed_count += 1
                    outcomes.append({"ordinalIndex": idx, "name": tc.get("name", f"Test #{idx+1}"), "stdin": stdin,
                                     "expectedOutput": expected, "actualOutput": out, "passed": True,
                                     "status": "PASSED", "errorMessage": "", "executionTimeMs": elapsed})
                else:
                    outcomes.append({"ordinalIndex": idx, "name": tc.get("name", f"Test #{idx+1}"), "stdin": stdin,
                                     "expectedOutput": expected, "actualOutput": out, "passed": False,
                                     "status": "WRONG_ANSWER", "errorMessage": "Output mismatch.", "executionTimeMs": elapsed})
                    if overall == "PASSED":
                        overall = "WRONG_ANSWER"
                        first_err = "Output mismatch."
            except subprocess.TimeoutExpired:
                elapsed = timeout_sec * 1000
                total_ms += elapsed
                outcomes.append({"ordinalIndex": idx, "name": tc.get("name", f"Test #{idx+1}"), "stdin": stdin,
                                 "expectedOutput": expected, "actualOutput": "", "passed": False,
                                 "status": "TIME_LIMIT_EXCEEDED", "errorMessage": f"Timed out after {timeout_sec}s.", "executionTimeMs": elapsed})
                overall = "TIME_LIMIT_EXCEEDED"
                if not first_err:
                    first_err = f"Timed out after {timeout_sec}s."

        return {"compiled": True, "executionSucceeded": overall in ("PASSED", "WRONG_ANSWER"),
                "passed": passed_count == len(test_cases[:25]), "correctnessStatus": overall,
                "stdout": first_stdout, "errorMessage": first_err, "compilationTimeMs": 0,
                "executionTimeMs": total_ms, "testResults": outcomes,
                "passedTestCount": passed_count, "totalTestCount": len(test_cases[:25])}
    except subprocess.TimeoutExpired:
        return {"compiled": True, "executionSucceeded": False, "passed": False, "correctnessStatus": "TIME_LIMIT_EXCEEDED",
                "stdout": "", "errorMessage": f"Timed out after {timeout_sec}s.", "compilationTimeMs": 0,
                "executionTimeMs": timeout_sec * 1000, "testResults": [], "passedTestCount": 0, "totalTestCount": len(test_cases)}
    finally:
        shutil.rmtree(workspace, ignore_errors=True)
        SEMAPHORE.release()


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path == "/health":
            self._send(200, {"status": "UP", "language": "python", "version": "3.12"})
        else:
            self._send(404, {"error": "not found"})

    def do_POST(self):
        if self.path != "/execute":
            self._send(404, {"error": "not found"})
            return
        supplied = self.headers.get("X-Worker-Token", "")
        if not TOKEN or not hmac.compare_digest(supplied, TOKEN):
            self._send(401, {"error": "unauthorized"})
            return
        length = int(self.headers.get("Content-Length", "0"))
        if length > 524288:
            self._send(413, {"error": "payload too large"})
            return
        payload = json.loads(self.rfile.read(length).decode("utf-8"))
        res = run_candidate(payload.get("sourceCode", ""), payload.get("testCases", []),
                            min(DEFAULT_TIMEOUT, int(payload.get("execTimeoutSeconds", DEFAULT_TIMEOUT))))
        if res.get("__busy"):
            self._send(503, {"error": "worker busy"})
        else:
            self._send(200, res)

    def _send(self, code: int, body: dict):
        data = json.dumps(body).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def log_message(self, format, *args):
        return


if __name__ == "__main__":
    if not TOKEN:
        raise SystemExit("WORKER_AUTH_TOKEN is required (fail-closed).")
    os.makedirs(WORK_ROOT, exist_ok=True)
    ThreadingHTTPServer(("0.0.0.0", PORT), Handler).serve_forever()
