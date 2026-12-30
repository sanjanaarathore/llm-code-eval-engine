package com.evalengine.dto;

import java.util.List;
import java.util.Map;

public final class AnalyticsResponse {

    private AnalyticsResponse() {
    }

    public record ModelStatsItem(
            String modelName,
            int totalResponses,
            int compiledCount,
            double compileRate,
            int verifiedCount,
            int passedCount,
            double passRate,
            int wins,
            int losses,
            int ties,
            double winRate,
            double avgExecutionTimeMs,
            double avgGenerationLatencyMs
    ) {
    }

    public record DailyTrendPoint(
            String date,
            int evaluations,
            int reviewed,
            int failed,
            int datasetRecords
    ) {
    }

    public record ScoreDistributionItem(
            int score,
            int readability,
            int efficiency,
            int correctness,
            int maintainability
    ) {
    }

    public record FailureCategoryItem(String category, int count) {
    }

    public record PreferenceDistributionItem(String label, int count) {
    }

    public record DatasetGrowthPoint(String date, int cumulativeRecords) {
    }

    public record DashboardSummary(
            long totalEvaluations,
            long demoEvaluations,
            long liveEvaluations,
            long evaluatedCount,
            long pendingReviews,
            long completedReviews,
            long failedCount,
            long cancelledCount,
            long activeCount,
            long successfulCompilations,
            long totalModelResponses,
            double compilationRate,
            long verifiedResponses,
            long passedResponses,
            Double testPassRate,
            Double avgExecutionTimeMs,
            long availableDatasetRecords,
            List<EvalTaskResponse> recentEvaluations,
            List<DailyTrendPoint> activityTrend,
            List<ModelStatsItem> modelComparison
    ) {
    }

    public record AnalyticsOverview(
            DashboardSummary summary,
            List<PreferenceDistributionItem> preferenceDistribution,
            List<ScoreDistributionItem> scoreDistribution,
            List<FailureCategoryItem> failureCategories,
            List<DatasetGrowthPoint> datasetGrowth,
            Map<String, String> metricDefinitions
    ) {
    }
}
