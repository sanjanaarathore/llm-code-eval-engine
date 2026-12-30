package com.evalengine.controller;

import com.evalengine.dto.AnalyticsResponse;
import com.evalengine.security.SecurityUtils;
import com.evalengine.service.eval.AnalyticsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/analytics")
public class AnalyticsController {

    private final AnalyticsService analytics;

    public AnalyticsController(AnalyticsService analytics) {
        this.analytics = analytics;
    }

    @GetMapping("/dashboard")
    public AnalyticsResponse.DashboardSummary dashboard() {
        return analytics.dashboard(SecurityUtils.requireCurrentPrincipal());
    }

    @GetMapping("/overview")
    public AnalyticsResponse.AnalyticsOverview overview() {
        return analytics.overview(SecurityUtils.requireCurrentPrincipal());
    }
}
