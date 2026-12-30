package com.evalengine.dto;

import java.time.Instant;
import java.util.List;

public final class DatasetDtos {

    private DatasetDtos() {
    }

    public record ReviewMetadataRecord(
            Long taskId,
            String className,
            String executionMode,
            String modelA,
            String modelB,
            double temperatureA,
            double temperatureB,
            String preferredVariant,
            int readabilityScore,
            int efficiencyScore,
            int correctnessScore,
            int maintainabilityScore,
            String rationale,
            boolean compiledA,
            boolean compiledB,
            String correctnessStatusA,
            String correctnessStatusB,
            long executionTimeMsA,
            long executionTimeMsB,
            Instant reviewedAt
    ) {
    }

    public record DatasetValidationReport(
            boolean valid,
            int totalRecords,
            int excludedTies,
            int excludedIncomplete,
            int excludedDuplicates,
            int excludedDemo,
            int excludedUnverified,
            int failedPreferredCount,
            int invalidJsonLines,
            String manifestSha256,
            String exportTier,
            List<String> warnings
    ) {
        public DatasetValidationReport(boolean valid, int totalRecords, int excludedTies, int excludedIncomplete,
                                       int failedPreferredCount, int invalidJsonLines, List<String> warnings) {
            this(valid, totalRecords, excludedTies, excludedIncomplete, 0, 0, 0,
                    failedPreferredCount, invalidJsonLines, null, "research", warnings);
        }
    }

    public record DatasetPreviewResponse(
            String format,
            int totalRecords,
            List<String> previewLines,
            boolean truncated,
            DatasetValidationReport validation
    ) {
    }

    public record ExportHistoryItem(
            Long id,
            String format,
            int recordCount,
            int warningsCount,
            String filtersSummary,
            String exportedByUsername,
            Instant createdAt
    ) {
    }

    public record ExportFilter(
            String format,
            boolean excludeFailedPreferred,
            boolean includeTies,
            String mode,
            String model,
            Instant from,
            Instant to,
            String tier
    ) {
        public ExportFilter(String format, boolean excludeFailedPreferred, boolean includeTies,
                            String mode, String model, Instant from, Instant to) {
            this(format, excludeFailedPreferred, includeTies, mode, model, from, to, "research");
        }

        public boolean isStrict() {
            return "strict".equalsIgnoreCase(tier);
        }

        public String summary() {
            var parts = new java.util.ArrayList<String>();
            if (tier != null && !tier.isBlank()) parts.add("tier=" + tier);
            if (mode != null && !mode.isBlank()) parts.add("mode=" + mode);
            if (model != null && !model.isBlank()) parts.add("model=" + model);
            if (excludeFailedPreferred) parts.add("excludeFailedPreferred=true");
            if (includeTies) parts.add("includeTies=true");
            if (from != null) parts.add("from=" + from);
            if (to != null) parts.add("to=" + to);
            return parts.isEmpty() ? "none" : String.join(", ", parts);
        }
    }
}
