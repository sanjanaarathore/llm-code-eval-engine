package com.evalengine.controller;

import com.evalengine.dto.CreateEvalRequest;
import com.evalengine.dto.EvalPageResponse;
import com.evalengine.dto.EvalTaskResponse;
import com.evalengine.security.SecurityUtils;
import com.evalengine.service.eval.EvalOrchestrationService;
import com.evalengine.service.eval.EvalTaskQueryService;
import com.evalengine.service.eval.JavaClassNameValidator;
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

/** Exposes evaluation creation, async lifecycle controls, search/pagination, and retrieval. */
@RestController
public class EvalTaskController {

    private final EvalOrchestrationService orchestration;
    private final EvalTaskQueryService queries;

    public EvalTaskController(EvalOrchestrationService orchestration, EvalTaskQueryService queries) {
        this.orchestration = orchestration;
        this.queries = queries;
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
    public ResponseEntity<EvalTaskResponse> retry(@PathVariable long id) {
        return ResponseEntity.accepted().body(orchestration.retry(id, SecurityUtils.requireCurrentPrincipal()));
    }

    @DeleteMapping("/api/v1/evals/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        queries.delete(id, SecurityUtils.requireCurrentPrincipal());
        return ResponseEntity.noContent().build();
    }
}
