package com.evalengine.service.export;

import com.evalengine.dto.DatasetDtos;
import com.evalengine.dto.DpoDatasetRecord;
import com.evalengine.dto.SftDatasetRecord;
import com.evalengine.model.DatasetExportRecord;
import com.evalengine.model.EvalTaskStatus;
import com.evalengine.model.ModelResponse;
import com.evalengine.model.PreferenceReview;
import com.evalengine.repository.DatasetExportRecordRepository;
import com.evalengine.repository.EvalTaskRepository;
import com.evalengine.repository.PreferenceReviewRepository;
import com.evalengine.repository.UserAccountRepository;
import com.evalengine.security.UserPrincipal;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Streams validated, UTF-8 JSON Lines datasets (DPO, SFT, and review metadata) in bounded batches.
 * Each batch executes inside a short read-only transaction so no JDBC connection is held across slow HTTP writes.
 */
@Service
public class JsonlExportService {

    private static final int BATCH_SIZE = 100;
    private static final int PREVIEW_LIMIT = 25;
    private static final Set<EvalTaskStatus> INCOMPLETE_STATUSES = Set.of(
            EvalTaskStatus.PENDING, EvalTaskStatus.GENERATING, EvalTaskStatus.COMPILING,
            EvalTaskStatus.EXECUTING, EvalTaskStatus.EVALUATED, EvalTaskStatus.FAILED, EvalTaskStatus.CANCELLED
    );

    private final PreferenceReviewRepository reviews;
    private final EvalTaskRepository tasks;
    private final DatasetExportRecordRepository exportHistory;
    private final UserAccountRepository users;
    private final ObjectMapper mapper;
    private final ObjectWriter writer;
    private final TransactionTemplate readTx;
    private final TransactionTemplate writeTx;

    public JsonlExportService(PreferenceReviewRepository reviews,
                              EvalTaskRepository tasks,
                              DatasetExportRecordRepository exportHistory,
                              UserAccountRepository users,
                              ObjectMapper mapper,
                              PlatformTransactionManager transactionManager) {
        this.reviews = reviews;
        this.tasks = tasks;
        this.exportHistory = exportHistory;
        this.users = users;
        this.mapper = mapper;
        this.writer = mapper.writer().without(SerializationFeature.INDENT_OUTPUT);
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
        this.writeTx = new TransactionTemplate(transactionManager);
    }

    /** Convenience method returning full DPO JSONL string (preserved for focused unit tests). */
    @Transactional(readOnly = true)
    public String exportDpo() {
        var sb = new StringBuilder();
        for (var review : reviews.findAllByEvalTaskStatusAndPreferredVariantNotOrderByIdAsc(EvalTaskStatus.REVIEWED, "TIE")) {
            try {
                sb.append(writer.writeValueAsString(toDpoRecord(review))).append('\n');
            } catch (IOException ex) {
                throw new IllegalStateException("Could not serialize DPO record.", ex);
            }
        }
        return sb.toString();
    }

    /** Convenience method returning full SFT JSONL string (preserved for focused unit tests). */
    @Transactional(readOnly = true)
    public String exportSft() {
        var sb = new StringBuilder();
        for (var review : reviews.findAllByEvalTaskStatusAndPreferredVariantNotOrderByIdAsc(EvalTaskStatus.REVIEWED, "TIE")) {
            try {
                var dpo = toDpoRecord(review);
                var sft = new SftDatasetRecord(dpo.prompt(), dpo.chosen(), dpo.chosenModel(), dpo.executionMode(), dpo.chosenPassed());
                sb.append(writer.writeValueAsString(sft)).append('\n');
            } catch (IOException ex) {
                throw new IllegalStateException("Could not serialize SFT record.", ex);
            }
        }
        return sb.toString();
    }

    /** Streams JSONL without holding a database connection open during client network writes. */
    public void streamExport(DatasetDtos.ExportFilter filter, UserPrincipal principal, OutputStream outputStream) throws IOException {
        var out = new BufferedWriter(new OutputStreamWriter(outputStream, StandardCharsets.UTF_8));
        var counters = new ExportCounters();
        java.security.MessageDigest digest = newSha256();
        int pageNum = 0;

        while (true) {
            final int currentPage = pageNum++;
            BatchPayload payload = readTx.execute(status -> {
                Page<PreferenceReview> batch = fetchBatch(principal, currentPage);
                List<String> lines = new ArrayList<>(batch.getContent().size());
                for (PreferenceReview review : batch.getContent()) {
                    if (!passesFilter(review, filter, counters)) {
                        continue;
                    }
                    try {
                        lines.add(writer.writeValueAsString(mapRecord(review, filter.format())));
                        counters.included++;
                    } catch (IOException ex) {
                        counters.invalidJsonLines++;
                        counters.warnings.add("Task #" + review.getEvalTask().getId() + ": serialization error.");
                    }
                }
                return new BatchPayload(lines, batch.hasNext());
            });
            if (payload == null) {
                break;
            }
            for (String line : payload.lines()) {
                byte[] bytes = (line + "\n").getBytes(StandardCharsets.UTF_8);
                digest.update(bytes);
                out.write(line);
                out.write('\n');
            }
            out.flush();
            if (!payload.hasNext()) {
                break;
            }
        }

        if (counters.failedPreferred > 0) {
            counters.warnings.add(counters.failedPreferred + " included record(s) have a preferred solution that did not pass compilation/tests.");
        }
        String manifestHash = java.util.HexFormat.of().formatHex(digest.digest());

        writeTx.executeWithoutResult(status -> {
            var history = new DatasetExportRecord();
            history.setExportedBy(users.findById(principal.getId()).orElse(null));
            history.setFormat(filter.format());
            history.setRecordCount(counters.included);
            history.setWarningsCount(counters.warnings.size());
            history.setFiltersSummary(filter.summary());
            history.setExportTier(filter.isStrict() ? "strict" : "research");
            history.setManifestSha256(manifestHash);
            history.setDatasetVersion("v4-" + manifestHash.substring(0, 12));
            exportHistory.save(history);
        });
    }

    @Transactional(readOnly = true)
    public DatasetDtos.DatasetPreviewResponse preview(DatasetDtos.ExportFilter filter, UserPrincipal principal) {
        List<String> lines = new ArrayList<>();
        var counters = new ExportCounters();
        java.security.MessageDigest digest = newSha256();
        int pageNum = 0;

        long incompleteCount = principal.isPrivilegedReviewer()
                ? tasks.countByStatusIn(INCOMPLETE_STATUSES)
                : tasks.countByOwnerIdAndStatusIn(principal.getId(), INCOMPLETE_STATUSES);
        counters.excludedIncomplete = (int) incompleteCount;

        while (true) {
            Page<PreferenceReview> batch = fetchBatch(principal, pageNum++);
            for (PreferenceReview review : batch.getContent()) {
                if (!passesFilter(review, filter, counters)) {
                    continue;
                }
                try {
                    String json = writer.writeValueAsString(mapRecord(review, filter.format()));
                    mapper.readTree(json);
                    digest.update((json + "\n").getBytes(StandardCharsets.UTF_8));
                    if (lines.size() < PREVIEW_LIMIT) {
                        lines.add(json);
                    }
                    counters.included++;
                } catch (IOException ex) {
                    counters.invalidJsonLines++;
                    counters.warnings.add("Task #" + review.getEvalTask().getId() + ": serialization error.");
                }
            }
            if (!batch.hasNext()) {
                break;
            }
        }

        if (counters.failedPreferred > 0) {
            counters.warnings.add(counters.failedPreferred + " included record(s) have a preferred solution that did not pass compilation/tests.");
        }
        String manifestHash = java.util.HexFormat.of().formatHex(digest.digest());

        var report = new DatasetDtos.DatasetValidationReport(
                counters.invalidJsonLines == 0,
                counters.included,
                counters.excludedTies,
                counters.excludedIncomplete,
                counters.excludedDuplicates,
                counters.excludedDemo,
                counters.excludedUnverified,
                counters.failedPreferred,
                counters.invalidJsonLines,
                manifestHash,
                filter.isStrict() ? "strict" : "research",
                counters.warnings
        );
        return new DatasetDtos.DatasetPreviewResponse(
                filter.format(), counters.included, lines, counters.included > PREVIEW_LIMIT, report);
    }

    @Transactional(readOnly = true)
    public List<DatasetDtos.ExportHistoryItem> history(UserPrincipal principal) {
        var page = PageRequest.of(0, 50);
        var records = principal.isPrivilegedReviewer()
                ? exportHistory.findAllByOrderByCreatedAtDesc(page)
                : exportHistory.findAllByExportedByIdOrderByCreatedAtDesc(principal.getId(), page);
        return records.stream()
                .map(r -> new DatasetDtos.ExportHistoryItem(
                        r.getId(),
                        r.getFormat(),
                        r.getRecordCount(),
                        r.getWarningsCount(),
                        r.getFiltersSummary(),
                        r.getExportedBy() == null ? "system" : r.getExportedBy().getUsername(),
                        r.getCreatedAt()
                )).toList();
    }

    private Page<PreferenceReview> fetchBatch(UserPrincipal principal, int pageNum) {
        var pageable = PageRequest.of(pageNum, BATCH_SIZE);
        return principal.isPrivilegedReviewer()
                ? reviews.findAllByEvalTaskStatusOrderByIdAsc(EvalTaskStatus.REVIEWED, pageable)
                : reviews.findAllByEvalTaskStatusAndEvalTaskOwnerIdOrderByIdAsc(
                        EvalTaskStatus.REVIEWED, principal.getId(), pageable);
    }

    private boolean passesFilter(PreferenceReview review, DatasetDtos.ExportFilter filter, ExportCounters counters) {
        String choice = review.getPreferredVariant();
        boolean isTie = "TIE".equals(choice) || "ABSTAIN".equals(choice);
        if (isTie && !("metadata".equalsIgnoreCase(filter.format()) && filter.includeTies())) {
            counters.excludedTies++;
            return false;
        }
        var task = review.getEvalTask();
        boolean strict = filter.isStrict();
        if (strict && task.getExecutionMode() == com.evalengine.model.ExecutionMode.DEMO) {
            counters.excludedDemo++;
            return false;
        }
        if (filter.mode() != null && !filter.mode().isBlank()
                && !task.getExecutionMode().name().equalsIgnoreCase(filter.mode().trim())) {
            return false;
        }
        if (filter.model() != null && !filter.model().isBlank()) {
            String target = filter.model().trim().toLowerCase(Locale.ROOT);
            boolean matchesModel = task.getModelA().toLowerCase(Locale.ROOT).contains(target)
                    || task.getModelB().toLowerCase(Locale.ROOT).contains(target);
            if (!matchesModel) {
                return false;
            }
        }
        if (filter.from() != null && review.getReviewedAt().isBefore(filter.from())) {
            return false;
        }
        if (filter.to() != null && review.getReviewedAt().isAfter(filter.to())) {
            return false;
        }
        if (!isTie) {
            if (strict && task.isDuplicateDetected() && "dpo".equalsIgnoreCase(filter.format())) {
                counters.excludedDuplicates++;
                return false;
            }
            ModelResponse preferredResp = findVariant(review, choice);
            boolean verifiedPass = preferredResp.isCompiled()
                    && preferredResp.getTotalTestCount() > 0
                    && preferredResp.isPassed()
                    && preferredResp.getCorrectnessStatus() == com.evalengine.model.CorrectnessStatus.PASSED;
            if (strict && !verifiedPass) {
                counters.excludedUnverified++;
                return false;
            }
            boolean preferredHealthy = preferredResp.isCompiled() && (preferredResp.getTotalTestCount() == 0
                    ? preferredResp.isExecutionSucceeded()
                    : preferredResp.isPassed());
            if (!preferredHealthy) {
                if (filter.excludeFailedPreferred()) {
                    return false;
                }
                counters.failedPreferred++;
            }
        }
        return true;
    }

    /** Deterministic train/validation/test split grouped by problem family or normalized prompt (80/10/10). */
    public static String assignSplit(String groupKey) {
        String key = groupKey == null ? "" : groupKey.trim().toLowerCase(Locale.ROOT);
        int bucket = Math.floorMod(key.hashCode(), 10);
        if (bucket == 0) return "test";
        if (bucket == 1) return "val";
        return "train";
    }

    private static java.security.MessageDigest newSha256() {
        try {
            return java.security.MessageDigest.getInstance("SHA-256");
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private Object mapRecord(PreferenceReview review, String format) {
        return switch (format.toLowerCase(Locale.ROOT)) {
            case "sft" -> {
                var dpo = toDpoRecord(review);
                yield new SftDatasetRecord(dpo.prompt(), dpo.chosen(), dpo.chosenModel(), dpo.executionMode(), dpo.chosenPassed());
            }
            case "metadata" -> toMetadataRecord(review);
            default -> toDpoRecord(review);
        };
    }

    private DpoDatasetRecord toDpoRecord(PreferenceReview review) {
        String preferred = review.getPreferredVariant();
        String rejected = "A".equals(preferred) ? "B" : "A";
        var chosenResp = findVariant(review, preferred);
        var rejectedResp = findVariant(review, rejected);
        return new DpoDatasetRecord(
                review.getEvalTask().getPrompt(),
                chosenResp.getGeneratedCode(),
                rejectedResp.getGeneratedCode(),
                review.getReadabilityScore(),
                review.getEfficiencyScore(),
                review.getCorrectnessScore(),
                review.getMaintainabilityScore(),
                review.getRationale(),
                chosenResp.getModelName(),
                rejectedResp.getModelName(),
                review.getEvalTask().getExecutionMode().name(),
                chosenResp.isPassed(),
                rejectedResp.isPassed()
        );
    }

    private DatasetDtos.ReviewMetadataRecord toMetadataRecord(PreferenceReview review) {
        var task = review.getEvalTask();
        var a = findVariant(review, "A");
        var b = findVariant(review, "B");
        return new DatasetDtos.ReviewMetadataRecord(
                task.getId(),
                task.getClassName(),
                task.getExecutionMode().name(),
                task.getModelA(),
                task.getModelB(),
                task.getTemperatureA(),
                task.getTemperatureB(),
                review.getPreferredVariant(),
                review.getReadabilityScore(),
                review.getEfficiencyScore(),
                review.getCorrectnessScore(),
                review.getMaintainabilityScore(),
                review.getRationale(),
                a.isCompiled(),
                b.isCompiled(),
                a.getCorrectnessStatus().name(),
                b.getCorrectnessStatus().name(),
                a.getExecutionTimeMs(),
                b.getExecutionTimeMs(),
                review.getReviewedAt()
        );
    }

    private ModelResponse findVariant(PreferenceReview review, String label) {
        return review.getEvalTask().getModelResponses().stream()
                .filter(response -> label.equals(response.getVariantLabel()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Reviewed task is missing source for variant " + label));
    }

    private record BatchPayload(List<String> lines, boolean hasNext) {
    }

    private static final class ExportCounters {
        int included;
        int excludedTies;
        int excludedIncomplete;
        int excludedDuplicates;
        int excludedDemo;
        int excludedUnverified;
        int failedPreferred;
        int invalidJsonLines;
        final List<String> warnings = new ArrayList<>();
    }
}
