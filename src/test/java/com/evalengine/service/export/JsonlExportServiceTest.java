package com.evalengine.service.export;

import com.evalengine.model.CorrectnessStatus;
import com.evalengine.model.EvalTask;
import com.evalengine.model.EvalTaskStatus;
import com.evalengine.model.ExecutionMode;
import com.evalengine.model.ModelResponse;
import com.evalengine.model.PreferenceReview;
import com.evalengine.repository.DatasetExportRecordRepository;
import com.evalengine.repository.EvalTaskRepository;
import com.evalengine.repository.PreferenceReviewRepository;
import com.evalengine.repository.UserAccountRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JsonlExportServiceTest {

    @Mock private PreferenceReviewRepository reviews;
    @Mock private EvalTaskRepository tasks;
    @Mock private DatasetExportRecordRepository exportHistory;
    @Mock private UserAccountRepository users;
    @Mock private org.springframework.transaction.PlatformTransactionManager txManager;

    private final ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    private JsonlExportService service() {
        return new JsonlExportService(reviews, tasks, exportHistory, users, mapper, txManager);
    }

    @Test
    void exportsOneCompactJsonObjectPerReviewWithCorrectPreferenceDirection() throws Exception {
        when(reviews.findAllByEvalTaskStatusAndPreferredVariantNotOrderByIdAsc(EvalTaskStatus.REVIEWED, "TIE"))
                .thenReturn(List.of(review("A"), review("B")));
        var output = service().exportDpo();
        var lines = output.lines().toList();

        assertTrue(output.endsWith("\n"));
        assertEquals(2, lines.size());
        var first = mapper.readTree(lines.getFirst());
        var second = mapper.readTree(lines.getLast());
        assertEquals("Choose café\nusing Java", first.path("prompt").asText());
        assertEquals("class A {\n}", first.path("chosen").asText());
        assertEquals("class B {\n}", first.path("rejected").asText());
        assertEquals("class B {\n}", second.path("chosen").asText());
        assertEquals("class A {\n}", second.path("rejected").asText());
        assertEquals(5, first.path("readabilityScore").asInt());
        assertEquals(3, first.path("efficiencyScore").asInt());
        assertEquals(5, first.path("correctnessScore").asInt());
        assertEquals(4, first.path("maintainabilityScore").asInt());
        assertEquals("Clearer\nimplementation", first.path("rationale").asText());
        assertEquals("DEMO", first.path("executionMode").asText());
    }

    @Test
    void exportsPromptAndPreferredCompletionForSft() throws Exception {
        when(reviews.findAllByEvalTaskStatusAndPreferredVariantNotOrderByIdAsc(EvalTaskStatus.REVIEWED, "TIE"))
                .thenReturn(List.of(review("B")));
        var output = service().exportSft();
        var record = mapper.readTree(output);
        assertEquals("Choose café\nusing Java", record.path("prompt").asText());
        assertEquals("class B {\n}", record.path("completion").asText());
        assertFalse(record.has("rejected"));
    }

    @Test
    void returnsEmptyOutputWhenThereAreNoDecisiveReviews() {
        assertEquals("", service().exportDpo());
        verify(reviews).findAllByEvalTaskStatusAndPreferredVariantNotOrderByIdAsc(EvalTaskStatus.REVIEWED, "TIE");
    }

    private PreferenceReview review(String preferred) {
        var task = new EvalTask();
        task.setPrompt("Choose café\nusing Java");
        task.setExecutionMode(ExecutionMode.DEMO);
        for (var label : List.of("A", "B")) {
            var response = new ModelResponse();
            response.setVariantLabel(label);
            response.setModelName("demo-" + label);
            response.setGeneratedCode("class " + label + " {\n}");
            response.setCompiled(true);
            response.setPassed(true);
            response.setCorrectnessStatus(CorrectnessStatus.PASSED);
            task.addModelResponse(response);
        }
        var review = new PreferenceReview();
        review.setEvalTask(task);
        review.setPreferredVariant(preferred);
        review.setReadabilityScore(5);
        review.setEfficiencyScore(3);
        review.setCorrectnessScore(5);
        review.setMaintainabilityScore(4);
        review.setRationale("Clearer\nimplementation");
        return review;
    }
}
