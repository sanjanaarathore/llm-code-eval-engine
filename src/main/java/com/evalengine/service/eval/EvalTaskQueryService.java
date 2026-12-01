package com.evalengine.service.eval;

import com.evalengine.dto.EvalTaskResponse;
import com.evalengine.model.EvalTask;
import com.evalengine.repository.EvalTaskRepository;
import com.evalengine.repository.PreferenceReviewRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Loads evaluations and maps them to API responses within read transactions. */
@Service
@Transactional(readOnly = true)
public class EvalTaskQueryService {

    private final EvalTaskRepository tasks;
    private final PreferenceReviewRepository reviews;

    /** Creates the query service with task and review repositories. */
    public EvalTaskQueryService(EvalTaskRepository tasks, PreferenceReviewRepository reviews) {
        this.tasks = tasks;
        this.reviews = reviews;
    }

    /** Returns one evaluation or raises a not-found error. */
    public EvalTaskResponse get(long id) {
        var task = tasks.findById(id).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Evaluation task " + id + " was not found."));
        return EvalTaskResponse.from(task, reviews.findByEvalTaskId(id).orElse(null));
    }

    /** Lists evaluations in ascending task ID order. */
    public List<EvalTaskResponse> list() {
        var allTasks = tasks.findAllByOrderByIdAsc();
        if (allTasks.isEmpty()) {
            return List.of();
        }
        var reviewsByTask = reviews.findAllByEvalTaskIdIn(allTasks.stream().map(EvalTask::getId).toList())
                .stream()
                .collect(Collectors.toMap(review -> review.getEvalTask().getId(), Function.identity()));
        return allTasks.stream().map(task -> EvalTaskResponse.from(task, reviewsByTask.get(task.getId()))).toList();
    }
}
