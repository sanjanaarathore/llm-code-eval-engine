package com.evalengine.controller;

import com.evalengine.dto.CreateEvalRequest;
import com.evalengine.dto.EvalPageResponse;
import com.evalengine.dto.EvalTaskResponse;
import com.evalengine.dto.TestCaseDto;
import com.evalengine.model.AiReview;
import com.evalengine.model.CandidateAttempt;
import com.evalengine.repository.CandidateAttemptRepository;
import com.evalengine.security.SecurityUtils;
import com.evalengine.service.eval.AiJudgeService;
import com.evalengine.service.eval.EvalOrchestrationService;
import com.evalengine.service.eval.EvalTaskQueryService;
import com.evalengine.service.eval.JavaClassNameValidator;
import com.evalengine.service.eval.TestProposalService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;
import java.util.Map;

/** Exposes evaluation creation, async lifecycle controls, retries, repairs, AI judge, and retrieval. */
@RestController
public class EvalTaskController {

    private final EvalOrchestrationService orchestration;
    private final EvalTaskQueryService queries;
    private final AiJudgeService aiJudgeService;
    private final TestProposalService testProposalService;
    private final CandidateAttemptRepository attemptRepository;

    public EvalTaskController(EvalOrchestrationService orchestration,
                              EvalTaskQueryService queries,
                              AiJudgeService aiJudgeService,
                              TestProposalService testProposalService,
                              CandidateAttemptRepository attemptRepository) {
        this.orchestration = orchestration;
        this.queries = queries;
        this.aiJudgeService = aiJudgeService;
        this.testProposalService = testProposalService;
        this.attemptRepository = attemptRepository;
    }

    /** Queues an asynchronous A/B evaluation and returns 202 Accepted with its resource location. */
    @PostMapping("/api/evals")
    public ResponseEntity<EvalTaskResponse> create(@Valid @RequestBody CreateEvalRequest request) {
        if (!JavaClassNameValidator.isValid(request.className())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "className must be a valid ASCII Java class name.");
        }
        var principal = SecurityUtils.requireCurrentPrincipal();
        var created = orchestration.submitAsync(request, principal);
        var location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.accepted().location(location).body(created);
    }

    @GetMapping("/api/evals/{id}")
    public EvalTaskResponse get(@PathVariable long id) {
        return queries.get(id, SecurityUtils.requireCurrentPrincipal());
    }

    @GetMapping("/api/evals")
    public List<EvalTaskResponse> list() {
        return queries.list(SecurityUtils.requireCurrentPrincipal());
    }

    @GetMapping("/api/v1/evals")
    public EvalPageResponse search(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String model,
            @RequestParam(required = false) String reviewStatus,
            @RequestParam(required = false) String mode,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "createdAt,desc") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size
    ) {
        return queries.search(SecurityUtils.requireCurrentPrincipal(),
                search, status, model, reviewStatus, mode, from, to, sort, page, size);
    }

    @GetMapping("/api/v1/evals/next-pending")
    public ResponseEntity<EvalTaskResponse> nextPending(@RequestParam(required = false) Long excludeId) {
        var next = queries.nextPendingReview(SecurityUtils.requireCurrentPrincipal(), excludeId);
        return next == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(next);
    }

    @PostMapping("/api/v1/evals/{id}/cancel")
    public EvalTaskResponse cancel(@PathVariable long id) {
        return orchestration.cancel(id, SecurityUtils.requireCurrentPrincipal());
    }

    @PostMapping("/api/v1/evals/{id}/retry")
    public ResponseEntity<EvalTaskResponse> retry(
            @PathVariable long id,
            @RequestParam(required = false) String variant
    ) {
        return ResponseEntity.accepted().body(orchestration.retry(id, variant, SecurityUtils.requireCurrentPrincipal()));
    }

    public record CandidateAttemptView(
            Long id, String variantLabel, int attemptNumber, int repairAttempt, boolean isRepair,
            String providerId, String modelName, String returnedModel, String strategyLabel,
            String promptTemplateVersion, String requestId, String finishReason,
            String candidateStatus, String correctnessStatus, String errorMessage,
            String extractedCode, String sourceDiff, long generationLatencyMs,
            long compilationTimeMs, long executionTimeMs, Integer promptTokens,
            Integer completionTokens, Integer totalTokens, int passedTestCount,
            int totalTestCount, int holdoutPassedCount, int holdoutTotalCount,
            java.time.Instant createdAt
    ) {
        static CandidateAttemptView from(CandidateAttempt a) {
            return new CandidateAttemptView(
                    a.getId(), a.getVariantLabel(), a.getAttemptNumber(), a.getRepairAttempt(), a.isRepair(),
                    a.getProviderId(), a.getModelName(), a.getReturnedModel(), a.getStrategyLabel(),
                    a.getPromptTemplateVersion(), a.getRequestId(), a.getFinishReason(),
                    a.getCandidateStatus(), a.getCorrectnessStatus().name(), a.getErrorMessage(),
                    a.getExtractedCode(), a.getSourceDiff(), a.getGenerationLatencyMs(),
                    a.getCompilationTimeMs(), a.getExecutionTimeMs(), a.getPromptTokens(),
                    a.getCompletionTokens(), a.getTotalTokens(), a.getPassedTestCount(),
                    a.getTotalTestCount(), a.getHoldoutPassedCount(), a.getHoldoutTotalCount(),
                    a.getCreatedAt()
            );
        }
    }

    public record AiReviewView(
            Long id, String judgeProvider, String judgeModel, boolean selfEvaluationWarning,
            String preferredVariant, String uncertainty,
            Integer readabilityA, Integer maintainabilityA, Integer efficiencyA, Integer correctnessA,
            Integer readabilityB, Integer maintainabilityB, Integer efficiencyB, Integer correctnessB,
            String summaryJson, long latencyMs, Integer totalTokens, java.time.Instant createdAt
    ) {
        static AiReviewView from(AiReview r) {
            return new AiReviewView(
                    r.getId(), r.getJudgeProvider(), r.getJudgeModel(), r.isSelfEvaluationWarning(),
                    r.getPreferredVariant(), r.getUncertainty(),
                    r.getReadabilityA(), r.getMaintainabilityA(), r.getEfficiencyA(), r.getCorrectnessA(),
                    r.getReadabilityB(), r.getMaintainabilityB(), r.getEfficiencyB(), r.getCorrectnessB(),
                    r.getSummaryJson(), r.getLatencyMs(), r.getTotalTokens(), r.getCreatedAt()
            );
        }
    }

    @PostMapping("/api/v1/evals/{id}/repair")
    public CandidateAttemptView repair(
            @PathVariable long id,
            @RequestParam String variant
    ) {
        return CandidateAttemptView.from(orchestration.repairCandidate(id, variant, SecurityUtils.requireCurrentPrincipal()));
    }

    @GetMapping("/api/v1/evals/{id}/attempts")
    public List<CandidateAttemptView> attempts(@PathVariable long id) {
        var task = queries.get(id, SecurityUtils.requireCurrentPrincipal());
        if (task.blindActive()) {
            return List.of();
        }
        return attemptRepository.findAllByEvalTaskIdOrderByAttemptNumberAscRepairAttemptAscVariantLabelAsc(id)
                .stream().map(CandidateAttemptView::from).toList();
    }

    @PostMapping("/api/v1/evals/{id}/ai-review")
    public AiReviewView triggerAiReview(@PathVariable long id) {
        return AiReviewView.from(aiJudgeService.judgeTask(id, SecurityUtils.requireCurrentPrincipal()));
    }

    @GetMapping("/api/v1/evals/{id}/ai-review")
    public List<AiReviewView> getAiReviews(@PathVariable long id) {
        return aiJudgeService.listForTask(id, SecurityUtils.requireCurrentPrincipal())
                .stream().map(AiReviewView::from).toList();
    }

    @PostMapping("/api/v1/system/propose-tests")
    public List<TestCaseDto.TestCaseInput> proposeTests(@RequestBody Map<String, Object> body) {
        String prompt = body.get("prompt") == null ? "" : String.valueOf(body.get("prompt"));
        int maxCases = body.get("maxCases") instanceof Number n ? n.intValue() : 6;
        return testProposalService.proposeInputs(prompt, maxCases);
    }

    @DeleteMapping("/api/v1/evals/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        queries.delete(id, SecurityUtils.requireCurrentPrincipal());
        return ResponseEntity.noContent().build();
    }
}
