package com.evalengine.worker;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * Standalone HTTP server for isolated Java compilation and test-case execution.
 * Intended to run in a dedicated, non-root, internal-network container with zero app secrets.
 */
public final class SandboxWorkerApplication {

    private static final int MAX_REQUEST_BYTES = 2 * 1024 * 1024;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private SandboxWorkerApplication() {
    }

    public static void main(String[] args) throws IOException {
        System.setProperty("sun.net.httpserver.maxReqTime", "30");
        System.setProperty("sun.net.httpserver.maxRspTime", "180");

        int port = envInt("WORKER_PORT", 8090);
        Path workDir = Path.of(env("WORKER_WORK_DIR", System.getProperty("java.io.tmpdir")));
        int maxConcurrency = envInt("WORKER_MAX_CONCURRENCY", 2);
        int compileTimeout = envInt("WORKER_COMPILE_TIMEOUT_SECONDS", 5);
        int execTimeout = envInt("WORKER_EXEC_TIMEOUT_SECONDS", 5);
        int maxOutputBytes = envInt("WORKER_MAX_OUTPUT_BYTES", 65536);
        int maxHeapMb = envInt("WORKER_MAX_HEAP_MB", 128);
        String authToken = env("WORKER_AUTH_TOKEN", "").trim();
        boolean allowUnauth = "true".equalsIgnoreCase(env("WORKER_ALLOW_UNAUTHENTICATED", "false"));

        if (authToken.isBlank() && !allowUnauth) {
            throw new IllegalStateException(
                    "WORKER_AUTH_TOKEN must be configured (fail-closed). Set WORKER_ALLOW_UNAUTHENTICATED=true only for isolated local tests.");
        }

        WorkerRunner runner = new WorkerRunner(workDir, maxConcurrency, compileTimeout, execTimeout, maxOutputBytes, maxHeapMb);
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 32);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());

        server.createContext("/health", exchange -> {
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                writeJson(exchange, 405, Map.of("error", "Method not allowed"));
                return;
            }
            writeJson(exchange, 200, Map.of(
                    "status", "UP",
                    "service", "sandbox-worker",
                    "javaVersion", System.getProperty("java.version"),
                    "availableSlots", runner.availableSlots(),
                    "maxConcurrency", runner.maxConcurrency()
            ));
        });

        server.createContext("/execute", exchange -> {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                writeJson(exchange, 405, Map.of("error", "Method not allowed"));
                return;
            }
            if (!authorized(exchange, authToken, allowUnauth)) {
                writeJson(exchange, 401, Map.of("error", "Unauthorized worker request"));
                return;
            }
            byte[] body = readBounded(exchange.getRequestBody(), MAX_REQUEST_BYTES);
            if (body == null) {
                writeJson(exchange, 413, Map.of("error", "Request body exceeds maximum allowed size"));
                return;
            }
            WorkerRunner.WorkerRequest request;
            try {
                request = MAPPER.readValue(body, WorkerRunner.WorkerRequest.class);
            } catch (Exception exception) {
                writeJson(exchange, 400, Map.of("error", "Invalid JSON payload"));
                return;
            }
            try {
                WorkerRunner.WorkerResponse response = runner.execute(request);
                writeJson(exchange, 200, response);
            } catch (WorkerRunner.BusyException busy) {
                writeJson(exchange, 429, Map.of("error", busy.getMessage()));
            }
        });

        Runtime.getRuntime().addShutdownHook(new Thread(() -> server.stop(2)));
        server.start();
        System.out.println("Sandbox worker listening on port " + port + " (maxConcurrency=" + maxConcurrency + ")");
    }

    static boolean authorized(HttpExchange exchange, String expectedToken, boolean allowUnauthenticated) {
        if (expectedToken == null || expectedToken.isBlank()) {
            return allowUnauthenticated;
        }
        String provided = exchange.getRequestHeaders().getFirst("X-Worker-Token");
        if (provided == null || provided.isBlank()) {
            return false;
        }
        return MessageDigest.isEqual(
                expectedToken.getBytes(StandardCharsets.UTF_8),
                provided.getBytes(StandardCharsets.UTF_8)
        );
    }

    private static byte[] readBounded(InputStream in, int maxBytes) throws IOException {
        byte[] data = in.readNBytes(maxBytes + 1);
        return data.length > maxBytes ? null : data;
    }

    private static void writeJson(HttpExchange exchange, int status, Object payload) throws IOException {
        byte[] bytes = MAPPER.writeValueAsBytes(payload);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null ? fallback : value;
    }

    private static int envInt(String name, int fallback) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }
}
