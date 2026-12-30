package com.evalengine.service.eval;

import com.evalengine.config.AppProperties;
import com.evalengine.dto.TestCaseDto;
import com.evalengine.service.llm.LlmClient;
import com.evalengine.service.llm.OpenAiCompatibleLlmClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Uses local Ollama or configured LLM to propose edge-case test inputs.
 *
 * <p>All proposed cases are strictly flagged {@code source=AI_PROPOSAL} and {@code verified=false}:
 * expected outputs are NEVER treated as ground truth until independently verified by a trusted
 * reference solution, fixture, or human confirmation.
 */
@Service
public class TestProposalService {

    private final LlmClient llmClient;
    private final AppProperties properties;
    private final ObjectMapper mapper;

    public TestProposalService(LlmClient llmClient, AppProperties properties, ObjectMapper mapper) {
        this.llmClient = llmClient;
        this.properties = properties;
        this.mapper = mapper;
    }

    public List<TestCaseDto.TestCaseInput> proposeInputs(String prompt, int maxCases) {
        if (prompt == null || prompt.isBlank()) {
            throw new IllegalArgumentException("Problem prompt is required.");
        }
        if (!(llmClient instanceof OpenAiCompatibleLlmClient openAiClient)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "AI test proposal requires local Ollama or a configured live LLM provider.");
        }
        int count = Math.max(1, Math.min(10, maxCases));
        String systemPrompt = """
                You are a QA test-case engineer. Propose diverse stdin test inputs covering:
                regular cases, boundary values, duplicates, negative numbers, empty/zero cases, and integer overflow risks.
                Return ONLY a JSON array of objects: [{"name":"...","category":"boundary|negative|empty|duplicate|overflow|standard","stdin":"...","proposedExpectedOutput":"..."}].
                Do NOT invent hidden facts; mark uncertain outputs as "".
                """;
        var outcome = openAiClient.completeText(
                systemPrompt,
                "Problem:\n" + prompt.trim() + "\nGenerate up to " + count + " distinct test inputs.",
                properties.llm().modelA(),
                0.2,
                768
        );
        String raw = outcome.content() == null ? "" : outcome.content().trim();
        if (raw.startsWith("```")) {
            int nl = raw.indexOf('\n');
            int end = raw.lastIndexOf("```");
            if (nl > 0 && end > nl) {
                raw = raw.substring(nl + 1, end).trim();
            }
        }
        List<TestCaseDto.TestCaseInput> result = new ArrayList<>();
        Set<String> seenStdin = new LinkedHashSet<>();
        try {
            JsonNode arr = mapper.readTree(raw);
            if (arr.isArray()) {
                for (JsonNode n : arr) {
                    if (result.size() >= count) break;
                    String stdin = n.path("stdin").asText("");
                    if (!seenStdin.add(stdin.trim())) continue;
                    String name = n.path("name").asText("Proposal #" + (result.size() + 1));
                    String category = n.path("category").asText("standard");
                    String expected = n.path("proposedExpectedOutput").asText("");
                    result.add(new TestCaseDto.TestCaseInput(
                            name, stdin, expected, category, "VISIBLE", "AI_PROPOSAL", false, "NORMALIZED", null
                    ));
                }
            }
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Model did not return a valid JSON array of test proposals.");
        }
        return result;
    }
}
