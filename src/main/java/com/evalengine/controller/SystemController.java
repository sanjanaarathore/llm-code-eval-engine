package com.evalengine.controller;

import com.evalengine.config.AppProperties;
import com.evalengine.dto.SystemStatusResponse;
import com.evalengine.model.ExecutionMode;
import com.evalengine.service.llm.DemoProblemCatalog;
import com.evalengine.service.llm.LlmClient;
import com.evalengine.service.sandbox.CodeExecutionClient;
import com.evalengine.service.sandbox.OutputComparator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/system")
public class SystemController {

    private final AppProperties properties;
    private final LlmClient llmClient;
    private final CodeExecutionClient executionClient;
    private final String datasourceUrl;

    public SystemController(AppProperties properties,
                            LlmClient llmClient,
                            CodeExecutionClient executionClient,
                            @Value("${spring.datasource.url:}") String datasourceUrl) {
        this.properties = properties;
        this.llmClient = llmClient;
        this.executionClient = executionClient;
        this.datasourceUrl = datasourceUrl;
    }

    @GetMapping("/status")
    public SystemStatusResponse status() {
        var health = executionClient.checkHealth();
        ExecutionMode mode = llmClient.executionMode();
        String dbType = datasourceUrl.contains(":postgresql:") ? "PostgreSQL" : "H2";
        return new SystemStatusResponse(
                properties.llm().mode(),
                mode,
                mode == ExecutionMode.DEMO,
                properties.demo() != null && properties.demo().seedEnabled(),
                health.mode(),
                health.available(),
                health.message(),
                dbType,
                properties.llm().parsedAvailableModels(),
                properties.llm().modelA(),
                properties.llm().modelB(),
                properties.sandbox().compileTimeoutSeconds(),
                properties.sandbox().execTimeoutSeconds(),
                properties.appVersion(),
                OutputComparator.POLICY_DESCRIPTION
        );
    }

    @GetMapping("/demo-problems")
    public List<DemoProblemCatalog.DemoProblemSummary> demoProblems() {
        return DemoProblemCatalog.summaries();
    }
}
