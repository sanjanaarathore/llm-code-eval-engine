# LLM Code Eval Engine

A Java 21 backend that generates two candidate Java solutions for a coding prompt, records how they compile and run, and turns human preferences into training datasets. It prepares data for reinforcement learning from human feedback (RLHF), supervised fine-tuning (SFT), and direct preference optimization (DPO). Training happens downstream.

## Architecture

1. **Generate.** `POST /api/evals` persists a `PENDING` task. The orchestrator requests variants A and B concurrently, at sampling temperatures 0.2 and 0.8.
2. **Evaluate.** The engine removes Markdown fences, compiles each candidate with `javac`, and runs it in a separate JVM and temporary directory. Compilation and execution each have a five-second timeout. Both results are persisted together and the task becomes `EVALUATED`. In this implementation, `passed` means the program exited successfully. It does not establish semantic correctness against a test oracle.
3. **Review.** A reviewer selects `A`, `B`, or `TIE`, scores readability and efficiency from 1 to 5, and provides a rationale. A successful submission changes the task to `REVIEWED`.
4. **Export.** DPO rows contain the prompt, chosen and rejected solutions, scores, and rationale. SFT rows contain the prompt and chosen completion. Both exports omit ties and write one compact JSON object per line.

The build uses Maven. Spring Boot 3.5 provides Spring MVC, Jakarta Validation, Spring Data JPA, and `RestClient`. H2 stores evaluations and reviews in memory during local development. Jackson writes JSON and JSONL. Tests use JUnit 5, Mockito, and MockMvc. The A/B orchestrator uses Java 21 virtual threads and `CompletableFuture`.

## Quickstart

Install a Java 21 **JDK** and Maven 3.9. Start the service on port 8080.

```sh
mvn spring-boot:run
```

Run the tests in a separate terminal.

```sh
mvn test
```

Mock mode is the default and requires no credentials. It returns two deterministic solutions to a fixed summation problem, regardless of the prompt, so the API and persistence flow can be exercised offline. H2 data is cleared when the application stops.

## Try the API

Run these examples in a POSIX-compatible shell with `curl` and `jq` installed. Create an evaluation and capture its ID.

```sh
base_url=http://localhost:8080

evaluation=$(curl --fail-with-body --silent --show-error \
  -H 'Content-Type: application/json' \
  --data '{"prompt":"Write a Java program that prints the sum of 1 through 1000.","className":"SumDemo"}' \
  "$base_url/api/evals")
printf '%s\n' "$evaluation" | jq .
id=$(printf '%s\n' "$evaluation" | jq -er .id)
```

Submit a human review for that evaluation.

```sh
curl --fail-with-body --silent --show-error \
  -H 'Content-Type: application/json' \
  --data '{"preferredVariant":"A","readabilityScore":5,"efficiencyScore":5,"rationale":"The closed-form sum avoids iterating over the range."}' \
  "$base_url/api/evals/$id/review"
```

Download the two datasets.

```sh
curl --fail-with-body --silent --show-error \
  --output dpo-dataset.jsonl "$base_url/api/export/dpo.jsonl"

curl --fail-with-body --silent --show-error \
  --output sft-dataset.jsonl "$base_url/api/export/sft.jsonl"
```

Use `GET /api/evals` to list evaluations and `GET /api/evals/{id}` to retrieve one evaluation with its variants and optional review. Invalid requests return structured JSON with field errors where applicable. Missing tasks return `404`. Repeated reviews or reviews of pending tasks return `409`.

## Sample JSONL

The example review produces this line in `dpo-dataset.jsonl`.

```jsonl
{"prompt":"Write a Java program that prints the sum of 1 through 1000.","chosen":"public class SumDemo {\n    public static void main(String[] args) {\n        long limit = 1000;\n        System.out.println(limit * (limit + 1) / 2);\n    }\n}","rejected":"public class SumDemo {\n    public static void main(String[] args) {\n        long total = 0;\n        for (int value = 1; value <= 1000; value++) {\n            total += value;\n        }\n        System.out.println(total);\n    }\n}","readabilityScore":5,"efficiencyScore":5,"rationale":"The closed-form sum avoids iterating over the range."}
```

The corresponding `sft-dataset.jsonl` line contains the preferred completion.

```jsonl
{"prompt":"Write a Java program that prints the sum of 1 through 1000.","completion":"public class SumDemo {\n    public static void main(String[] args) {\n        long limit = 1000;\n        System.out.println(limit * (limit + 1) / 2);\n    }\n}"}
```

## Docker

```sh
docker build -t llm-code-eval-engine .
docker run --rm -p 127.0.0.1:8080:8080 llm-code-eval-engine
```

The build stage runs the Maven tests and packages the application. The Alpine runtime uses a Java 21 JDK because the engine invokes `javac` at runtime. The service runs as a non-root user.

## Live mode and deployment boundaries

Set `EVAL_LLM_MODE=live`, `EVAL_LLM_API_URL` to the full chat completions URL, and `EVAL_LLM_API_KEY` through your environment or secret manager. Set `EVAL_LLM_MODEL_A` and `EVAL_LLM_MODEL_B` for your provider. Both default to `gpt-4o-mini`. Choose model IDs that accept the requested sampling temperatures.

The temporary workspace and process timeouts manage execution and cleanup. Generated code shares the service account's permissions and can access the service environment. The Docker image places the service and its child JVMs in the same container. Before enabling live evaluations with untrusted code, run candidates in a separate OS-level security boundary with restricted filesystem and network access, no service credentials, and CPU, memory, and output limits.

The default configuration is for local demos. Before exposing the API, add authentication and authorization, disable the H2 console, and configure a durable database with migrations.
