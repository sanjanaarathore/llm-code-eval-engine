package com.evalengine.service.export;

import com.evalengine.dto.DpoDatasetRecord;
import com.evalengine.dto.SftDatasetRecord;
import com.evalengine.model.EvalTaskStatus;
import com.evalengine.model.PreferenceReview;
import com.evalengine.repository.PreferenceReviewRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.function.Function;

/** Serializes decisive human reviews as UTF-8-compatible JSON Lines datasets. */
@Service
@Transactional(readOnly = true)
public class JsonlExportService {

    private final PreferenceReviewRepository reviews;
    private final ObjectWriter writer;

    /** Creates the exporter with a review repository and a compact JSON writer. */
    public JsonlExportService(PreferenceReviewRepository reviews, ObjectMapper mapper) {
        this.reviews = reviews;
        this.writer = mapper.writer().without(SerializationFeature.INDENT_OUTPUT);
    }

    /** Returns preference pairs with both Java variants and the review rubric. */
    public String exportDpo() {
        return export(Function.identity());
    }

    /** Returns prompts paired with their preferred Java completion. */
    public String exportSft() {
        return export(record -> new SftDatasetRecord(record.prompt(), record.chosen()));
    }

    private String export(Function<DpoDatasetRecord, ?> mapRecord) {
        var output = new StringBuilder();
        for (var review : reviews.findAllByEvalTaskStatusAndPreferredVariantNotOrderByIdAsc(
                EvalTaskStatus.REVIEWED, "TIE")) {
            var record = mapRecord.apply(toDpoRecord(review));
            try {
                output.append(writer.writeValueAsString(record)).append('\n');
            } catch (JsonProcessingException exception) {
                throw new IllegalStateException("Could not serialize a dataset record.", exception);
            }
        }
        return output.toString();
    }

    private DpoDatasetRecord toDpoRecord(PreferenceReview review) {
        var preferred = review.getPreferredVariant();
        var rejected = preferred.equals("A") ? "B" : "A";
        return new DpoDatasetRecord(review.getEvalTask().getPrompt(), codeFor(review, preferred),
                codeFor(review, rejected), review.getReadabilityScore(), review.getEfficiencyScore(), review.getRationale());
    }

    private String codeFor(PreferenceReview review, String label) {
        return review.getEvalTask().getModelResponses().stream()
                .filter(response -> label.equals(response.getVariantLabel()))
                .findFirst()
                .map(response -> response.getGeneratedCode())
                .orElseThrow(() -> new IllegalStateException("Reviewed task is missing source for variant " + label));
    }
}
