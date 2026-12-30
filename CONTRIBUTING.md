# Contributing

Thank you for your interest in the **LLM Code Evaluation Engine**.

## Development Workflow

1. Fork or branch from `main` using a descriptive branch name (e.g., `feat/...`, `fix/...`, `docs/...`).
2. Keep backend changes compliant with Java 21, Spring Boot 3.5, and Flyway schema migrations (never edit an already-released migration; add `V3__...sql`).
3. Keep frontend changes cleanly typed (`strict: true`), lint-clean (`npm run lint`), and accessible.
4. Never commit `.env` files, API keys, passwords, `node_modules/`, `target/`, `dist/`, or local database files.

## Running Checks Before Opening a Pull Request

```bash
# Backend
mvn verify

# Sandbox Worker
mvn -f sandbox-worker/pom.xml verify

# Frontend
cd frontend
npm run lint && npm run typecheck && npm test && npm run build
```

## Security Guidelines

- Do not weaken `sandbox-worker` isolation settings or introduce automatic fallback to host execution.
- Preserve server-side ownership checks and CSRF protection on all mutating endpoints.
- Never log secrets, credentials, session IDs, or `Authorization` headers.
