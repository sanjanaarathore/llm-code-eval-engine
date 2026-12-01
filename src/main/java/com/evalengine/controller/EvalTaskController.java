package com.evalengine.controller;

import com.evalengine.dto.CreateEvalRequest;
import com.evalengine.dto.EvalTaskResponse;
import com.evalengine.service.eval.EvalOrchestrationService;
import com.evalengine.service.eval.EvalTaskQueryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import javax.lang.model.SourceVersion;
import java.util.List;

/** Exposes evaluation creation and retrieval as JSON resources. */
@RestController
@RequestMapping("/api/evals")
public class EvalTaskController {

    private final EvalOrchestrationService orchestration;
    private final EvalTaskQueryService queries;

    /** Creates the controller with evaluation and query services. */
    public EvalTaskController(EvalOrchestrationService orchestration, EvalTaskQueryService queries) {
        this.orchestration = orchestration;
        this.queries = queries;
    }

    /** Runs both variants and returns the created evaluation with its resource location. */
    @PostMapping
    public ResponseEntity<EvalTaskResponse> create(@Valid @RequestBody CreateEvalRequest request) {
        if (SourceVersion.isKeyword(request.className(), SourceVersion.RELEASE_21)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "className must be a simple Java class name.");
        }
        var task = orchestration.evaluate(request.prompt(), request.className());
        var location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path("/{id}").buildAndExpand(task.getId()).toUri();
        return ResponseEntity.created(location).body(EvalTaskResponse.from(task, null));
    }

    /** Returns an evaluation, including both variants and any submitted review. */
    @GetMapping("/{id}")
    public EvalTaskResponse get(@PathVariable long id) {
        return queries.get(id);
    }

    /** Lists evaluation summaries with their variants and any reviews. */
    @GetMapping
    public List<EvalTaskResponse> list() {
        return queries.list();
    }
}
