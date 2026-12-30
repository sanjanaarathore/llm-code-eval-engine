package com.evalengine.service.eval;

import com.evalengine.dto.EvalPageResponse;
import com.evalengine.dto.EvalTaskResponse;
import com.evalengine.model.EvalTask;
import com.evalengine.model.EvalTaskStatus;
import com.evalengine.model.ExecutionMode;
import com.evalengine.model.PreferenceReview;
import com.evalengine.repository.EvalTaskRepository;
import com.evalengine.repository.PreferenceReviewRepository;
import com.evalengine.security.UserPrincipal;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class EvalTaskQueryService {

    private final EvalTaskRepository tasks;
    private final PreferenceReviewRepository reviews;

    public EvalTaskQueryService(EvalTaskRepository tasks, PreferenceReviewRepository reviews) {
        this.tasks = tasks;
        this.reviews = reviews;
    }

    public EvalTaskResponse get(long id, UserPrincipal principal) {
        var task = tasks.findWithDetailsById(id).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Evaluation task " + id + " was not found."));
        ensureReadable(task, principal);
        initializeLazyCollections(task);
        return EvalTaskResponse.from(task, reviews.findByEvalTaskId(id).orElse(null));
    }

    /** Legacy list endpoint capped to 200 items and scoped to the caller. */
    public List<EvalTaskResponse> list(UserPrincipal principal) {
        var page = PageRequest.of(0, 200);
        List<EvalTask> rows = principal.isPrivilegedReviewer()
                ? tasks.findAllByOrderByCreatedAtDesc(page)
                : tasks.findAllByOwnerIdOrderByCreatedAtDesc(principal.getId(), page);
        return mapWithReviews(rows);
    }

    public EvalPageResponse search(UserPrincipal principal,
                                   String search,
                                   String status,
                                   String model,
                                   String reviewStatus,
                                   String mode,
                                   String from,
                                   String to,
                                   String sortParam,
                                   int page,
                                   int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(100, size));
        Sort sort = parseSort(sortParam);
        Pageable pageable = PageRequest.of(safePage, safeSize, sort);

        Specification<EvalTask> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!principal.isPrivilegedReviewer()) {
                predicates.add(cb.equal(root.get("owner").get("id"), principal.getId()));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("prompt")), pattern),
                        cb.like(cb.lower(root.get("className")), pattern)
                ));
            }
            if (status != null && !status.isBlank()) {
                try {
                    predicates.add(cb.equal(root.get("status"), EvalTaskStatus.valueOf(status.trim().toUpperCase(Locale.ROOT))));
                } catch (IllegalArgumentException ignored) {
                    predicates.add(cb.disjunction());
                }
            }
            if (mode != null && !mode.isBlank()) {
                try {
                    predicates.add(cb.equal(root.get("executionMode"), ExecutionMode.valueOf(mode.trim().toUpperCase(Locale.ROOT))));
                } catch (IllegalArgumentException ignored) {
                    predicates.add(cb.disjunction());
                }
            }
            if (model != null && !model.isBlank()) {
                String pattern = "%" + model.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("modelA")), pattern),
                        cb.like(cb.lower(root.get("modelB")), pattern)
                ));
            }
            if ("reviewed".equalsIgnoreCase(reviewStatus)) {
                predicates.add(cb.equal(root.get("status"), EvalTaskStatus.REVIEWED));
            } else if ("pending".equalsIgnoreCase(reviewStatus)) {
                predicates.add(cb.equal(root.get("status"), EvalTaskStatus.EVALUATED));
            }
            Instant fromInstant = parseStartOfDay(from);
            if (fromInstant != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), fromInstant));
            }
            Instant toInstant = parseEndOfDay(to);
            if (toInstant != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), toInstant));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<EvalTask> result = tasks.findAll(spec, pageable);
        List<EvalTask> rows = result.getContent();
        rows.forEach(this::initializeLazyCollections);
        return new EvalPageResponse(
                mapWithReviews(rows),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    public EvalTaskResponse nextPendingReview(UserPrincipal principal, Long excludeId) {
        var pageable = PageRequest.of(0, 10);
        List<EvalTask> candidates = principal.isPrivilegedReviewer()
                ? tasks.findByStatusOrderByCreatedAtAsc(EvalTaskStatus.EVALUATED, pageable)
                : tasks.findByOwnerIdAndStatusOrderByCreatedAtAsc(principal.getId(), EvalTaskStatus.EVALUATED, pageable);
        return candidates.stream()
                .filter(task -> excludeId == null || !task.getId().equals(excludeId))
                .findFirst()
                .map(task -> {
                    initializeLazyCollections(task);
                    return EvalTaskResponse.from(task, null);
                })
                .orElse(null);
    }

    @Transactional
    public void delete(long id, UserPrincipal principal) {
        var task = tasks.findByIdForReview(id).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Evaluation task " + id + " was not found."));
        if (!principal.isAdmin() && (task.getOwner() == null || !task.getOwner().getId().equals(principal.getId()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the owner or an admin can delete this evaluation.");
        }
        if (task.getStatus().isActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cancel an active evaluation before deleting it.");
        }
        tasks.delete(task);
    }

    private List<EvalTaskResponse> mapWithReviews(List<EvalTask> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        rows.forEach(this::initializeLazyCollections);
        var ids = rows.stream().map(EvalTask::getId).toList();
        Map<Long, PreferenceReview> reviewsByTask = reviews.findAllByEvalTaskIdIn(ids).stream()
                .collect(Collectors.toMap(r -> r.getEvalTask().getId(), Function.identity(), (first, ignored) -> first));
        return rows.stream()
                .map(task -> EvalTaskResponse.from(task, reviewsByTask.get(task.getId())))
                .toList();
    }

    private void initializeLazyCollections(EvalTask task) {
        task.getTestCases().size();
        task.getModelResponses().forEach(r -> r.getTestResults().size());
        if (task.getOwner() != null) {
            task.getOwner().getUsername();
        }
    }

    private void ensureReadable(EvalTask task, UserPrincipal principal) {
        if (principal.isPrivilegedReviewer()) {
            return;
        }
        if (task.getOwner() == null || !task.getOwner().getId().equals(principal.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this evaluation.");
        }
    }

    private Sort parseSort(String sortParam) {
        if (sortParam == null || sortParam.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "createdAt");
        }
        String[] parts = sortParam.split(",");
        String field = switch (parts[0].trim()) {
            case "className" -> "className";
            case "status" -> "status";
            case "id" -> "id";
            default -> "createdAt";
        };
        Sort.Direction dir = parts.length > 1 && "asc".equalsIgnoreCase(parts[1].trim())
                ? Sort.Direction.ASC
                : Sort.Direction.DESC;
        return Sort.by(dir, field);
    }

    private Instant parseStartOfDay(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return LocalDate.parse(raw.trim()).atStartOfDay(ZoneOffset.UTC).toInstant();
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid 'from' date. Expected ISO format YYYY-MM-DD.");
        }
    }

    private Instant parseEndOfDay(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return LocalDate.parse(raw.trim()).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().minusMillis(1);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid 'to' date. Expected ISO format YYYY-MM-DD.");
        }
    }
}
