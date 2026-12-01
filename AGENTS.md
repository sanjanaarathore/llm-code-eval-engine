# llm-code-eval-engine

Build an LLM code-evaluation and RLHF benchmarking backend with Java 21 and Spring Boot 3.x. Use `com.evalengine` as the base package.

The backend accepts a Java coding prompt and generates two competing solutions, Variant A and Variant B, in parallel. It compiles and runs both solutions in isolated temporary workspaces with strict timeouts. A human reviewer ranks the variants, assigns rubric scores, and records a written rationale. Reviewed preference pairs are exported as valid JSON Lines (`.jsonl`) in DPO and SFT formats.

## Planned phases

1. **Project foundation.** Set up the Spring Boot project, persistence model, and REST DTO contracts.
2. **Variant generation.** Accept Java coding prompts and generate Variant A and Variant B concurrently.
3. **Sandbox evaluation.** Compile and run each variant in its own temporary workspace. Enforce strict timeouts for compilation and execution, capture results, and clean up temporary files. Use a process isolation boundary for generated code.
4. **Human review.** Present both variants and their evaluation results. Record the reviewer’s ranking, rubric scores, and written rationale.
5. **Dataset export.** Export reviewed prompts with chosen and rejected solutions for DPO and prompt–chosen solution records for SFT, with one valid JSON object per line.

## Engineering rules for every phase

- Use Java 21, records for DTOs, switch expressions where they simplify logic, and `var` where the type is clear.
- Do not use Lombok. Use standard Java getters and setters or records.
- Use constructor injection throughout. Do not use field-level `@Autowired`.
- Map JPA entities to response DTO records before returning data from REST controllers.
- Keep methods small and readable. Test behavior with JUnit 5 and use Mockito for collaborators as needed.
