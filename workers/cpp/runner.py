#!/usr/bin/env python3
"""Minimal isolated HTTP execution worker for C++17 candidate code (g++ -std=c++17)."""
import hmac
import json
import os
import shutil
import subprocess
import tempfile
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PORT = int(os.environ.get("WORKER_PORT", "8092"))
TOKEN = os.environ.get("WORKER_AUTH_TOKEN", "")
WORK_ROOT = os.environ.get("WORKER_WORK_DIR", "/work")
COMPILE_TIMEOUT = max(1, min(15, int(os.environ.get("WORKER_COMPILE_TIMEOUT_SECONDS", "5"))))
EXEC_TIMEOUT = max(1, min(15, int(os.environ.get("WORKER_EXEC_TIMEOUT_SECONDS", "5"))))
MAX_OUTPUT = max(1024, min(262144, int(os.environ.get("WORKER_MAX_OUTPUT_BYTES", "65536"))))
SEMAPHORE = threading.BoundedSemaphore(max(1, int(os.environ.get("WORKER_MAX_CONCURRENCY", "1"))))


def normalize_output(text: str) -> str:
    if not text:
        return ""
    lines = [line.rstrip(" \t") for line in text.replace("\r\n", "\n").replace("\r", "\n").split("\n")]
    while lines and lines[-1] == "":
        lines.pop()
    return "\n".join(lines)


def run_candidate(code: str, test_cases: list) -> dict:
    if not SEMAPHORE.acquire(timeout=2):
        return {"__busy": True}
    workspace = tempfile.mkdtemp(prefix="cppeval-", dir=WORK_ROOT)
    try:
        src = os.path.join(workspace, "solution.cpp")
        exe = os.path.join(workspace, "solution")
        with open(src, "w", encoding="utf-8") as f:
            f.write(code)
        env = {"PATH": "/usr/bin:/bin", "HOME": workspace, "TMPDIR": workspace}
        c_start = time.monotonic()
        try:
            comp = subprocess.run(["g++", "-std=c++17", "-O2", "-pipe", src, "-o", exe],
                                  capture_output=True, text=True, timeout=COMPILE_TIMEOUT, env=env, cwd=workspace)
        except subprocess.TimeoutExpired:
            return {"compiled": False, "executionSucceeded": False, "passed": False, "correctnessStatus": "TIME_LIMIT_EXCEEDED",
                    "stdout": "", "errorMessage": f"Compilation timed out after {COMPILE_TIMEOUT}s.",
                    "compilationTimeMs": COMPILE_TIMEOUT * 1000, "executionTimeMs": 0, "testResults": [], "passedTestCount": 0, "totalTestCount": len(test_cases)}
        comp_ms = int((time.monotonic() - c_start) * 1000)
        if comp.returncode != 0:
            return {"compiled": False, "executionSucceeded": False, "passed": False, "correctnessStatus": "COMPILATION_ERROR",
                    "stdout": "", "errorMessage": comp.stderr[:MAX_OUTPUT],
                    "compilationTimeMs": comp_ms, "executionTimeMs": 0, "testResults": [], "passedTestCount": 0, "totalTestCount": len(test_cases)}

        outcomes = []
        passed = 0
        total_ms = 0
        overall = "PASSED" if test_cases else "UNVERIFIED"
        first_stdout = ""
        first_err = ""
        for idx, tc in enumerate(test_cases[:25]):
            stdin = tc.get("stdin", "")
            expected = tc.get("expectedOutput", "")
            start = time.monotonic()
            try:
                proc = subprocess.run([exe], input=stdin, capture_output=True, text=True, timeout=EXEC_TIMEOUT, env=env, cwd=workspace)
                elapsed = int((time.monotonic() - start) * 1000)
                total_ms += elapsed
                out = proc.stdout[:MAX_OUTPUT]
                if idx == 0:
                    first_stdout = out
                if proc.returncode != 0:
                    outcomes.append({"ordinalIndex": idx, "name": tc.get("name", f"Test #{idx+1}"), "stdin": stdin,
                                     "expectedOutput": expected, "actualOutput": out, "passed": False,
                                     "status": "RUNTIME_ERROR", "errorMessage": proc.stderr[:MAX_OUTPUT], "executionTimeMs": elapsed})
                    overall = "RUNTIME_ERROR"
                elif normalize_output(expected) == normalize_output(out):
                    passed += 1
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
                elapsed = EXEC_TIMEOUT * 1000
                total_ms += elapsed
                outcomes.append({"ordinalIndex": idx, "name": tc.get("name", f"Test #{idx+1}"), "stdin": stdin,
                                 "expectedOutput": expected, "actualOutput": "", "passed": False,
                                 "status": "TIME_LIMIT_EXCEEDED", "errorMessage": f"Timed out after {EXEC_TIMEOUT}s.", "executionTimeMs": elapsed})
                overall = "TIME_LIMIT_EXCEEDED"
        return {"compiled": True, "executionSucceeded": overall in ("PASSED", "WRONG_ANSWER", "UNVERIFIED"),
                "passed": bool(test_cases) and passed == len(test_cases[:25]), "correctnessStatus": overall,
                "stdout": first_stdout, "errorMessage": first_err, "compilationTimeMs": comp_ms,
                "executionTimeMs": total_ms, "testResults": outcomes,
                "passedTestCount": passed, "totalTestCount": len(test_cases[:25])}
    finally:
        shutil.rmtree(workspace, ignore_errors=True)
        SEMAPHORE.release()


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path == "/health":
            self._send(200, {"status": "UP", "language": "cpp", "std": "c++17"})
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
        res = run_candidate(payload.get("sourceCode", ""), payload.get("testCases", []))
        self._send(503 if res.get("__busy") else 200, {"error": "worker busy"} if res.get("__busy") else res)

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
