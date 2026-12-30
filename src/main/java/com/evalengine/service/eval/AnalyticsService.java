package com.evalengine.service.eval;

import com.evalengine.dto.AnalyticsResponse;
import com.evalengine.dto.EvalTaskResponse;
import com.evalengine.model.CorrectnessStatus;
import com.evalengine.model.EvalTask;
import com.evalengine.model.EvalTaskStatus;
import com.evalengine.model.ExecutionMode;
import com.evalengine.model.ModelResponse;
import com.evalengine.model.PreferenceReview;
import com.evalengine.repository.EvalTaskRepository;
import com.evalengine.repository.PreferenceReviewRepository;
import com.evalengine.security.UserPrincipal;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class AnalyticsService {

    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC);

    private final EvalTaskRepository tasks;
    private final PreferenceReviewRepository reviews;

    public AnalyticsService(EvalTaskRepository tasks, PreferenceReviewRepository reviews) {
        this.tasks = tasks;
        this.reviews = reviews;
    }

    public AnalyticsResponse.DashboardSummary dashboard(UserPrincipal principal) {
        List<EvalTask> allTasks = loadScopedTasks(principal);
        Map<Long, PreferenceReview> reviewByTask = loadReviewsFor(allTasks);
        return buildSummary(allTasks, reviewByTask);
    }

    public AnalyticsResponse.AnalyticsOverview overview(UserPrincipal principal) {
        List<EvalTask> allTasks = loadScopedTasks(principal);
        Map<Long, PreferenceReview> reviewByTask = loadReviewsFor(allTasks);
        var summary = buildSummary(allTasks, reviewByTask);

        int prefA = 0, prefB = 0, prefTie = 0;
        Map<Integer, int[]> scoreBuckets = new TreeMap<>();
        for (int s = 1; s <= 5; s++) {
            scoreBuckets.put(s, new int[4]);
        }
        Map<String, Integer> datasetByDay = new TreeMap<>();

        for (PreferenceReview r : reviewByTask.values()) {
            switch (r.getPreferredVariant()) {
                case "A" -> prefA++;
                case "B" -> prefB++;
                default -> prefTie++;
            }
            scoreBuckets.get(r.getReadabilityScore())[0]++;
            scoreBuckets.get(r.getEfficiencyScore())[1]++;
            scoreBuckets.get(r.getCorrectnessScore())[2]++;
            scoreBuckets.get(r.getMaintainabilityScore())[3]++;
            if (!"TIE".equals(r.getPreferredVariant())) {
                String day = DAY_FMT.format(r.getReviewedAt());
                datasetByDay.merge(day, 1, Integer::sum);
            }
        }

        Map<String, Integer> failureCounts = new HashMap<>();
        for (EvalTask task : allTasks) {
            for (ModelResponse mr : task.getModelResponses()) {
                if (mr.getCorrectnessStatus() != CorrectnessStatus.PASSED
                        && mr.getCorrectnessStatus() != CorrectnessStatus.UNVERIFIED) {
                    failureCounts.merge(mr.getCorrectnessStatus().name(), 1, Integer::sum);
                }
            }
        }

        List<AnalyticsResponse.DatasetGrowthPoint> growth = new ArrayList<>();
        int running = 0;
        for (var entry : datasetByDay.entrySet()) {
            running += entry.getValue();
            growth.add(new AnalyticsResponse.DatasetGrowthPoint(entry.getKey(), running));
        }

        Map<String, String> definitions = new LinkedHashMap<>();
        definitions.put("Compilation Success Rate", "Percentage of generated model responses that compiled cleanly with javac without errors or timeouts.");
        definitions.put("Test Correctness Rate", "Percentage of test-verified responses where all configured test cases matched expected output under normalized comparison. Unverified runs without test cases are excluded from the denominator.");
        definitions.put("Model Win Rate", "wins / (wins + losses) across decisive human preference reviews (ties, abstentions, and same-model strategy comparisons excluded).");
        definitions.put("Average Execution Time", "Mean wall-clock execution duration in milliseconds across responses that completed compilation.");
        definitions.put("Exportable Dataset Records", "Count of reviewed evaluations where the reviewer chose A or B (ties and incomplete evaluations excluded).");

        return new AnalyticsResponse.AnalyticsOverview(
                summary,
                List.of(
                        new AnalyticsResponse.PreferenceDistributionItem("Solution A", prefA),
                        new AnalyticsResponse.PreferenceDistributionItem("Solution B", prefB),
                        new AnalyticsResponse.PreferenceDistributionItem("Tie", prefTie)
                ),
                scoreBuckets.entrySet().stream()
                        .map(e -> new AnalyticsResponse.ScoreDistributionItem(
                                e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2], e.getValue()[3]))
                        .toList(),
                failureCounts.entrySet().stream()
                        .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                        .map(e -> new AnalyticsResponse.FailureCategoryItem(e.getKey(), e.getValue()))
                        .toList(),
                growth,
                definitions
        );
    }

    private AnalyticsResponse.DashboardSummary buildSummary(List<EvalTask> allTasks,
                                                            Map<Long, PreferenceReview> reviewByTask) {
        long demoCount = allTasks.stream().filter(t -> t.getExecutionMode() == ExecutionMode.DEMO).count();
        long liveCount = allTasks.stream().filter(t -> t.getExecutionMode() == ExecutionMode.LIVE || t.getExecutionMode() == ExecutionMode.OLLAMA).count();
        long evaluatedCount = allTasks.stream().filter(t -> t.getStatus() == EvalTaskStatus.EVALUATED).count();
        long reviewedCount = allTasks.stream().filter(t -> t.getStatus() == EvalTaskStatus.REVIEWED).count();
        long failedCount = allTasks.stream().filter(t -> t.getStatus() == EvalTaskStatus.FAILED).count();
        long cancelledCount = allTasks.stream().filter(t -> t.getStatus() == EvalTaskStatus.CANCELLED).count();
        long activeCount = allTasks.stream().filter(t -> t.getStatus().isActive()).count();

        long totalResponses = 0, compiledResponses = 0, verifiedResponses = 0, passedResponses = 0;
        long execTimeSum = 0, execTimeCount = 0;
        long availableDatasetRecords = reviewByTask.values().stream()
                .filter(r -> !"TIE".equals(r.getPreferredVariant())
                        && !"ABSTAIN".equals(r.getPreferredVariant())
                        && r.getEvalTask().getStatus() == EvalTaskStatus.REVIEWED)
                .count();

        Map<String, int[]> trendMap = new TreeMap<>();
        Map<String, ModelAccumulator> modelMap = new HashMap<>();

        for (EvalTask task : allTasks) {
            String day = DAY_FMT.format(task.getCreatedAt());
            int[] dayStats = trendMap.computeIfAbsent(day, ignored -> new int[4]);
            dayStats[0]++;
            if (task.getStatus() == EvalTaskStatus.REVIEWED) dayStats[1]++;
            if (task.getStatus() == EvalTaskStatus.FAILED) dayStats[2]++;

            PreferenceReview review = reviewByTask.get(task.getId());
            if (review != null && !"TIE".equals(review.getPreferredVariant())) {
                dayStats[3]++;
            }

            for (ModelResponse mr : task.getModelResponses()) {
                totalResponses++;
                var acc = modelMap.computeIfAbsent(mr.getModelName(), ModelAccumulator::new);
                acc.total++;
                acc.genLatencySum += mr.getGenerationLatencyMs();
                if (mr.isCompiled()) {
                    compiledResponses++;
                    acc.compiled++;
                    execTimeSum += mr.getExecutionTimeMs();
                    execTimeCount++;
                    acc.execTimeSum += mr.getExecutionTimeMs();
                    acc.execTimeCount++;
                }
                if (mr.getTotalTestCount() > 0 && mr.getCorrectnessStatus() != CorrectnessStatus.NOT_RUN) {
                    verifiedResponses++;
                    acc.verified++;
                    if (mr.isPassed()) {
                        passedResponses++;
                        acc.passed++;
                    }
                }
                // Exclude same-model strategy comparisons from cross-model win rates honestly.
                if (review != null && !task.isStrategyComparisonExcluded()) {
                    if ("TIE".equals(review.getPreferredVariant()) || "ABSTAIN".equals(review.getPreferredVariant())) {
                        acc.ties++;
                    } else if (review.getPreferredVariant().equals(mr.getVariantLabel())) {
                        acc.wins++;
                    } else {
                        acc.losses++;
                    }
                }
            }
        }

        double compileRate = totalResponses == 0 ? 0.0 : (compiledResponses * 100.0) / totalResponses;
        Double testPassRate = verifiedResponses == 0 ? null : (passedResponses * 100.0) / verifiedResponses;
        Double avgExec = execTimeCount == 0 ? null : ((double) execTimeSum) / execTimeCount;

        var recent = allTasks.stream()
                .sorted(Comparator.comparing(EvalTask::getCreatedAt).reversed())
                .limit(8)
                .map(task -> {
                    task.getTestCases().size();
                    task.getModelResponses().forEach(r -> r.getTestResults().size());
                    return EvalTaskResponse.from(task, reviewByTask.get(task.getId()));
                })
                .toList();

        var trend = trendMap.entrySet().stream()
                .map(e -> new AnalyticsResponse.DailyTrendPoint(
                        e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2], e.getValue()[3]))
                .toList();

        var models = modelMap.values().stream()
                .sorted(Comparator.comparingInt((ModelAccumulator a) -> a.total).reversed())
                .map(ModelAccumulator::toDto)
                .toList();

        return new AnalyticsResponse.DashboardSummary(
                allTasks.size(), demoCount, liveCount, evaluatedCount, evaluatedCount, reviewedCount,
                failedCount, cancelledCount, activeCount, compiledResponses, totalResponses,
                compileRate, verifiedResponses, passedResponses, testPassRate, avgExec,
                availableDatasetRecords, recent, trend, models
        );
    }

    private List<EvalTask> loadScopedTasks(UserPrincipal principal) {
        // Load all scoped tasks in bounded pages (removes the previous hard 1,000-task cap).
        List<EvalTask> collected = new ArrayList<>();
        int pageNum = 0;
        final int batchSize = 500;
        while (true) {
            var pageable = PageRequest.of(pageNum++, batchSize);
            List<EvalTask> batch = principal.isPrivilegedReviewer()
                    ? tasks.findAllByOrderByCreatedAtDesc(pageable)
                    : tasks.findAllByOwnerIdOrderByCreatedAtDesc(principal.getId(), pageable);
            collected.addAll(batch);
            if (batch.size() < batchSize) {
                break;
            }
        }
        return collected;
    }

    private Map<Long, PreferenceReview> loadReviewsFor(List<EvalTask> taskList) {
        if (taskList.isEmpty()) return Map.of();
        var ids = taskList.stream().map(EvalTask::getId).toList();
        Map<Long, PreferenceReview> result = new HashMap<>();
        for (var r : reviews.findAllByEvalTaskIdIn(ids)) {
            result.putIfAbsent(r.getEvalTask().getId(), r);
        }
        return result;
    }

    private static final class ModelAccumulator {
        final String modelName;
        int total, compiled, verified, passed, wins, losses, ties;
        long execTimeSum, execTimeCount, genLatencySum;

        ModelAccumulator(String modelName) {
            this.modelName = modelName;
        }

        AnalyticsResponse.ModelStatsItem toDto() {
            double compileRate = total == 0 ? 0.0 : (compiled * 100.0) / total;
            double passRate = verified == 0 ? 0.0 : (passed * 100.0) / verified;
            int decisive = wins + losses;
            double winRate = decisive == 0 ? 0.0 : (wins * 100.0) / decisive;
            double avgExec = execTimeCount == 0 ? 0.0 : ((double) execTimeSum) / execTimeCount;
            double avgGen = total == 0 ? 0.0 : ((double) genLatencySum) / total;
            return new AnalyticsResponse.ModelStatsItem(
                    modelName, total, compiled, compileRate, verified, passed, passRate,
                    wins, losses, ties, winRate, avgExec, avgGen
            );
        }
    }
}
