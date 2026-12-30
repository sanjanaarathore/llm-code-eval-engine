package com.evalengine.controller;

import com.evalengine.service.benchmark.BenchmarkSuiteCatalog;
import com.evalengine.service.eval.PassAtKCalculator;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Exposes the versioned 50-problem benchmark suite and exact pass@k helper endpoint. */
@RestController
@RequestMapping("/api/v1/benchmarks")
public class BenchmarkController {

    @GetMapping("/suites")
    public Map<String, Object> suites() {
        return Map.of(
                "suiteId", BenchmarkSuiteCatalog.SUITE_ID,
                "suiteVersion", BenchmarkSuiteCatalog.SUITE_VERSION,
                "totalProblems", BenchmarkSuiteCatalog.all().size(),
                "presets", List.of(
                        Map.of("id", "small", "label", "Small (3 problems)", "count", 3),
                        Map.of("id", "medium", "label", "Medium (10 problems)", "count", 10),
                        Map.of("id", "full", "label", "Full Suite (50 problems)", "count", 50)
                ),
                "problems", BenchmarkSuiteCatalog.summaries()
        );
    }

    @GetMapping("/pass-at-k")
    public Map<String, Object> passAtK(@RequestParam int n, @RequestParam int c, @RequestParam int k) {
        Double value = PassAtKCalculator.estimate(n, c, k);
        return Map.of(
                "n", n,
                "c", c,
                "k", k,
                "passAtK", value == null ? "insufficient_samples" : value,
                "formula", "1 - C(n - c, k) / C(n, k) when n >= k"
        );
    }
}
