package com.evalengine.controller;

import com.evalengine.dto.AuthDtos;
import com.evalengine.dto.CreateEvalRequest;
import com.evalengine.dto.SubmitReviewRequest;
import com.evalengine.dto.TestCaseDto;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EvalApiTest {

    private final MockMvc mvc;
    private final ObjectMapper mapper;

    @Autowired
    EvalApiTest(MockMvc mvc, ObjectMapper mapper) {
        this.mvc = mvc;
        this.mapper = mapper;
    }

    @Test
    void unauthenticatedRequestsAreRejectedWithJson401() throws Exception {
        mvc.perform(get("/api/evals"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mvc.perform(get("/api/export/dpo.jsonl"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsInvalidRequestsWithStructuredFieldErrors() throws Exception {
        var session = registerAndLogin("validator_user", "validator@example.com");

        mvc.perform(post("/api/evals").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":" ","className":"../Main"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.prompt[0]").isString())
                .andExpect(jsonPath("$.fieldErrors.className[0]").isString());

        mvc.perform(post("/api/evals/1/review").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"preferredVariant":"C","readabilityScore":0,"efficiencyScore":6,"correctnessScore":5,"maintainabilityScore":5,"rationale":" "}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.preferredVariant[0]").isString())
                .andExpect(jsonPath("$.fieldErrors.readabilityScore[0]").isString())
                .andExpect(jsonPath("$.fieldErrors.efficiencyScore[0]").isString())
                .andExpect(jsonPath("$.fieldErrors.rationale[0]").isString());
    }

    @Test
    void enforcesUserIsolationAcrossPrivateEvaluations() throws Exception {
        var aliceSession = registerAndLogin("alice_iso", "alice@example.com");
        var bobSession = registerAndLogin("bob_iso", "bob@example.com");

        var task = createAndAwaitTask(aliceSession, "sum-integers", "Sum 1 to N", "AliceSum");
        long taskId = task.path("id").asLong();

        mvc.perform(get("/api/evals/{id}", taskId).session(bobSession))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/evals/{id}", taskId).session(bobSession).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/evals/{id}/review", taskId).session(bobSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewJson("A")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/evals/{id}/cancel", taskId).session(bobSession).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/evals/{id}/retry", taskId).session(bobSession).with(csrf()))
                .andExpect(status().isForbidden());
        // Verify Alice's task remains intact and EVALUATED after Bob's blocked requests.
        mvc.perform(get("/api/evals/{id}", taskId).session(aliceSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EVALUATED"));
    }

    @Test
    void fullWorkflowCreateEvaluateReviewAnalyticsAndStreamedExport() throws Exception {
        var session = registerAndLogin("flow_user", "flow@example.com");

        var decisive = createAndAwaitTask(session, "sum-integers", "Read N and print sum 1..N", "FlowSum");
        var tie = createAndAwaitTask(session, "fibonacci", "Print the N-th Fibonacci number", "FlowFib");
        long decisiveId = decisive.path("id").asLong();
        long tieId = tie.path("id").asLong();

        assertEquals(2, decisive.path("modelResponses").size());
        assertTrue(decisive.at("/modelResponses/0/passed").asBoolean());
        assertEquals("PASSED", decisive.at("/modelResponses/0/correctnessStatus").asText());

        mvc.perform(post("/api/evals/{id}/review", decisiveId).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewJson("B")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.preferredVariant").value("B"));

        // Duplicate review returns 409 Conflict
        mvc.perform(post("/api/evals/{id}/review", decisiveId).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewJson("A")))
                .andExpect(status().isConflict());

        // Tie review excluded from DPO/SFT exports
        mvc.perform(post("/api/evals/{id}/review", tieId).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewJson("TIE")))
                .andExpect(status().isCreated());

        // Analytics reflect real persisted evaluations
        mvc.perform(get("/api/v1/analytics/dashboard").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEvaluations").value(2))
                .andExpect(jsonPath("$.completedReviews").value(2))
                .andExpect(jsonPath("$.availableDatasetRecords").value(1));

        // Preview validates JSONL
        mvc.perform(get("/api/v1/exports/preview?format=dpo").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRecords").value(1))
                .andExpect(jsonPath("$.validation.valid").value(true))
                .andExpect(jsonPath("$.validation.excludedTies").value(1));

        // Streamed DPO download
        var dpoResult = mvc.perform(get("/api/export/dpo.jsonl").session(session))
                .andExpect(request().asyncStarted())
                .andReturn();
        var dpo = mvc.perform(asyncDispatch(dpoResult))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/x-ndjson"))
                .andExpect(header().string("Content-Disposition", containsString("dpo-dataset.jsonl")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertEquals(1, dpo.lines().count());
        var record = mapper.readTree(dpo);
        assertEquals(decisive.at("/modelResponses/1/generatedCode").asText(), record.path("chosen").asText());
        assertEquals(decisive.at("/modelResponses/0/generatedCode").asText(), record.path("rejected").asText());

        // Export history recorded
        mvc.perform(get("/api/v1/exports/history").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].format").value("dpo"))
                .andExpect(jsonPath("$[0].recordCount").value(1));

        // Delete owner task succeeds
        mvc.perform(delete("/api/v1/evals/{id}", tieId).session(session).with(csrf()))
                .andExpect(status().isNoContent());
    }

    private MockHttpSession registerAndLogin(String username, String email) throws Exception {
        var req = new AuthDtos.RegisterRequest(username, email, username + " Display", "StrongPass123!");
        var res = mvc.perform(post("/api/v1/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value(username))
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    private JsonNode createAndAwaitTask(MockHttpSession session, String problemId, String prompt, String className) throws Exception {
        var testCases = problemId.equals("sum-integers")
                ? List.of(new TestCaseDto.TestCaseInput("Small", "10\n", "55"))
                : List.of(new TestCaseDto.TestCaseInput("F10", "10\n", "55"));
        var req = new CreateEvalRequest(prompt, className, problemId, "demo-fast", "demo-readable", 0.2, 0.8, testCases);
        var createdResp = mvc.perform(post("/api/evals").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(req)))
                .andExpect(status().isAccepted())
                .andExpect(header().exists("Location"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        long id = mapper.readTree(createdResp).path("id").asLong();

        for (int attempt = 0; attempt < 60; attempt++) {
            var poll = mvc.perform(get("/api/evals/{id}", id).session(session))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            var json = mapper.readTree(poll);
            String status = json.path("status").asText();
            if ("EVALUATED".equals(status) || "FAILED".equals(status) || "CANCELLED".equals(status)) {
                assertEquals("EVALUATED", status, "Unexpected terminal state: " + json.path("failureMessage").asText());
                return json;
            }
            Thread.sleep(250);
        }
        throw new AssertionError("Evaluation task #" + id + " did not complete in time.");
    }

    private String reviewJson(String preferred) throws Exception {
        return mapper.writeValueAsString(new SubmitReviewRequest(preferred, 5, 4, 5, 5, "Très clair"));
    }
}
