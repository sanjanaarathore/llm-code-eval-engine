# System Architecture

## High-Level Overview

```mermaid
flowchart TB
    User["Developer / Reviewer"] --> Frontend["Frontend SPA (React 19, Vite, Monaco, Tailwind)"]
    Frontend -->|"REST JSON + Session Cookie + X-XSRF-TOKEN"| Nginx["Nginx Reverse Proxy (:8081)"]
    Nginx --> Backend["Spring Boot 3.5 Backend (:8080, JRE 21)"]

    Backend -->|"JPA / Flyway (app_net)"| Postgres[("PostgreSQL 16 (:5432)")]
    Backend -->|"Mock Catalog (DEMO)"| Catalog["DemoProblemCatalog (10 Problems)"]
    Backend -->|"HTTPS / Local HTTP"| LLM["OpenAI-Compatible API / Ollama"]
    Backend -->|"HTTP + X-Worker-Token\n(sandbox_net, internal: true)"| Worker["sandbox-worker (:8090, JDK 21)"]
    Worker -->|"Disposable /work tmpfs"| ChildJVM["Isolated Child javac / java"]
```

## Evaluation Lifecycle State Machine

```mermaid
stateDiagram-v2
    [*] --> PENDING : POST /api/evals (202 Accepted)
    PENDING --> GENERATING : Async worker picks up task
    PENDING --> CANCELLED : Cancel request
    GENERATING --> COMPILING : Both variants returned
    GENERATING --> FAILED : LLM error / timeout / unsupported demo prompt
    GENERATING --> CANCELLED : Cancel request
    COMPILING --> EXECUTING : Code extracted, dispatched to worker
    COMPILING --> CANCELLED : Cancel request
    COMPILING --> FAILED : Unexpected orchestration error
    EXECUTING --> EVALUATED : Both results persisted (even if compile/test failed)
    EXECUTING --> FAILED : Unexpected orchestration error
    EXECUTING --> CANCELLED : Cancel request
    EVALUATED --> REVIEWED : POST /api/evals/{id}/review (pessimistic lock)
    FAILED --> PENDING : POST /api/v1/evals/{id}/retry
    CANCELLED --> PENDING : POST /api/v1/evals/{id}/retry
    REVIEWED --> [*]
```

## Request & Evaluation Sequence

```mermaid
sequenceDiagram
    participant UI as React SPA
    participant API as Spring Boot API
    participant DB as PostgreSQL
    participant Async as Virtual-Thread Orchestrator
    participant LLM as LLM Client (Demo / OpenAI / Ollama)
    participant W as sandbox-worker

    UI->>API: POST /api/evals (with X-XSRF-TOKEN)
    API->>DB: Insert eval_task (PENDING) + eval_test_cases
    API->>Async: Dispatch async task (bounded Semaphore)
    API-->>UI: 202 Accepted + Location: /api/evals/{id}

    Async->>DB: Transition to GENERATING (short tx)
    par Variant A & Variant B
        Async->>LLM: generateCode(prompt, className, modelA, tempA)
        Async->>LLM: generateCode(prompt, className, modelB, tempB)
    end
    Async->>DB: Transition to COMPILING → EXECUTING
    par Isolated execution
        Async->>W: POST /execute (sourceA, testCases)
        Async->>W: POST /execute (sourceB, testCases)
    end
    Async->>DB: Persist model_response + test_case_results, mark EVALUATED

    loop Poll every 1.5s while active
        UI->>API: GET /api/evals/{id}
        API-->>UI: Current status & results
    end
```

## Dataset Export Workflow

```mermaid
flowchart LR
    Reviews[("Reviewed Tasks\n(status = REVIEWED)")] --> Filter{"Filter Pipeline\nmode / model / date /\nexcludeFailedPreferred"}
    Filter -->|"Tie excluded\n(unless metadata + includeTies)"| Skip["Excluded Counters"]
    Filter --> Map["Record Mapper"]
    Map --> DPO["DPO JSONL\n(chosen, rejected, 4 scores, rationale)"]
    Map --> SFT["SFT JSONL\n(prompt, chosen completion)"]
    Map --> Meta["Metadata JSONL\n(metrics, statuses, timestamps)"]
    DPO --> Stream["StreamingResponseBody (UTF-8, batched)"]
    SFT --> Stream
    Meta --> Stream
    Stream --> Audit[("dataset_exports\nhistory table")]
```
