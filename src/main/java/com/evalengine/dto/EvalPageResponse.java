package com.evalengine.dto;

import java.util.List;

public record EvalPageResponse(
        List<EvalTaskResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
}
