package com.evalengine.controller;

import com.evalengine.dto.CreateEvalRequest;
import com.evalengine.dto.SubmitReviewRequest;
import com.evalengine.exception.GlobalExceptionHandler;
import com.evalengine.service.export.JsonlExportService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

@SpringBootTest(properties = {"eval.llm.mode=mock", "spring.datasource.url=jdbc:h2:mem:eval-api-test"})
@AutoConfigureMockMvc
class EvalApiTest {

    private final MockMvc mvc;
    private final ObjectMapper mapper;

    @Autowired
    EvalApiTest(MockMvc mvc, ObjectMapper mapper) {
        this.mvc = mvc;
        this.mapper = mapper;
    }

    @Test
    void rejectsInvalidRequestsWithStructuredFieldErrors() throws Exception {
        mvc.perform(post("/api/evals").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":" ","className":"../Main"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.prompt[0]").isString())
                .andExpect(jsonPath("$.fieldErrors.className[0]").isString());

        mvc.perform(post("/api/evals/1/review").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"preferredVariant":"C","readabilityScore":0,"efficiencyScore":6,"rationale":" "}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.preferredVariant[0]").isString())
                .andExpect(jsonPath("$.fieldErrors.readabilityScore[0]").isString())
                .andExpect(jsonPath("$.fieldErrors.efficiencyScore[0]").isString())
                .andExpect(jsonPath("$.fieldErrors.rationale[0]").isString());

        mvc.perform(post("/api/evals").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void missingTaskReturnsStructuredNotFoundForLookupAndReview() throws Exception {
        long missingId = Long.MAX_VALUE;
        mvc.perform(get("/api/evals/{id}", missingId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value(containsString(Long.toString(missingId))));

        mvc.perform(post("/api/evals/{id}/review", missingId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewJson("A")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void unexpectedExportFailureReturnsJsonWithoutInternalDetails() throws Exception {
        var exports = mock(JsonlExportService.class);
        when(exports.exportDpo()).thenThrow(new IllegalStateException("Internal failure details"));
        var failingMvc = standaloneSetup(new ExportController(exports))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        failingMvc.perform(get("/api/export/dpo.jsonl").accept("application/x-ndjson"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.message").value("An unexpected error occurred."));
    }

    @Test
    void createsReviewsAndExportsDecisivePreferencesOnly() throws Exception {
        var decisive = createTask("Sum a range in Java");
        var tie = createTask("Another sum in Java");
        long decisiveId = decisive.path("id").asLong();
        long tieId = tie.path("id").asLong();
        mvc.perform(get("/api/evals/{id}", decisiveId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EVALUATED"))
                .andExpect(jsonPath("$.review").isEmpty());

        submitReview(decisiveId, "B");
        submitReview(tieId, "TIE");
        mvc.perform(post("/api/evals/{id}/review", decisiveId)
                        .contentType(MediaType.APPLICATION_JSON).content(reviewJson("A")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        mvc.perform(get("/api/evals"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + decisiveId + ")].status").value("REVIEWED"))
                .andExpect(jsonPath("$[?(@.id == " + decisiveId + ")].review.preferredVariant").value("B"));

        var dpo = download("/api/export/dpo.jsonl", "dpo-dataset.jsonl");
        assertEquals(1, dpo.lines().count());
        var record = mapper.readTree(dpo);
        assertEquals("Sum a range in Java", record.path("prompt").asText());
        assertEquals(decisive.at("/modelResponses/1/generatedCode").asText(), record.path("chosen").asText());
        assertEquals(decisive.at("/modelResponses/0/generatedCode").asText(), record.path("rejected").asText());
        assertEquals("Très clair", record.path("rationale").asText());
        var sft = download("/api/export/sft.jsonl", "sft-dataset.jsonl");
        assertEquals(1, sft.lines().count());
        assertEquals(record.path("chosen"), mapper.readTree(sft).path("completion"));
    }

    private JsonNode createTask(String prompt) throws Exception {
        var response = mvc.perform(post("/api/evals").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(new CreateEvalRequest(prompt, "Main"))))
                .andExpect(status().isCreated())
                .andExpect(header().exists(HttpHeaders.LOCATION))
                .andExpect(jsonPath("$.status").value("EVALUATED"))
                .andExpect(jsonPath("$.modelResponses[0].variantLabel").value("A"))
                .andExpect(jsonPath("$.modelResponses[1].variantLabel").value("B"))
                .andExpect(jsonPath("$.modelResponses[0].evalTask").doesNotExist())
                .andReturn().getResponse();
        return mapper.readTree(response.getContentAsString(StandardCharsets.UTF_8));
    }

    private void submitReview(long id, String preferred) throws Exception {
        mvc.perform(post("/api/evals/{id}/review", id).contentType(MediaType.APPLICATION_JSON)
                        .content(reviewJson(preferred)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.preferredVariant").value(preferred));
    }

    private String reviewJson(String preferred) throws Exception {
        return mapper.writeValueAsString(new SubmitReviewRequest(preferred, 5, 4, "Très clair"));
    }

    private String download(String path, String filename) throws Exception {
        return mvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/x-ndjson"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\""))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
