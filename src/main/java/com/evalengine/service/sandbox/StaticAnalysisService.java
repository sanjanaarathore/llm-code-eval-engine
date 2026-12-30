package com.evalengine.service.sandbox;

import com.evalengine.model.ModelResponse;
import com.evalengine.model.StaticAnalysisResult;
import com.evalengine.repository.StaticAnalysisResultRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Coordinates defensive static analysis via an isolated scanner worker when configured.
 *
 * <p>CRITICAL HONESTY GUARANTEE: when the isolated scanner service is unavailable or disabled,
 * this service persists explicit {@code UNAVAILABLE} scan-status records — it NEVER reports
 * "zero issues" when a scan did not execute.
 */
@Service
public class StaticAnalysisService {

    private final StaticAnalysisResultRepository results;
    private final String scannerUrl;

    public StaticAnalysisService(StaticAnalysisResultRepository results,
                                 @Value("${eval.scanner.url:}") String scannerUrl) {
        this.results = results;
        this.scannerUrl = scannerUrl == null ? "" : scannerUrl.trim();
    }

    @Transactional
    public List<StaticAnalysisResult> recordUnavailable(ModelResponse response) {
        List<String[]> tools = List.of(
                new String[]{"spotbugs+findsecbugs", "4.8.6+1.13.0", "SECURITY"},
                new String[]{"pmd", "7.7.0", "MAINTAINABILITY"},
                new String[]{"checkstyle", "10.20.2", "STYLE"},
                new String[]{"semgrep", "pinned", "SECURITY"}
        );
        List<StaticAnalysisResult> rows = tools.stream().map(t -> {
            StaticAnalysisResult r = new StaticAnalysisResult();
            r.setModelResponse(response);
            r.setToolName(t[0]);
            r.setToolVersion(t[1]);
            r.setScanStatus("UNAVAILABLE");
            r.setCategory("SCAN_STATUS");
            r.setSeverity("INFO");
            r.setEvidence(scannerUrl.isBlank()
                    ? "Isolated scanner container is not configured (EVAL_SCANNER_URL is unset). Scan was NOT executed; do not interpret as zero issues."
                    : "Isolated scanner container could not be reached. Scan was NOT executed.");
            r.setRemediation("Build and attach the isolated scanners/java image to run SpotBugs+FindSecBugs, PMD, Checkstyle, and Semgrep.");
            return r;
        }).toList();
        return results.saveAll(rows);
    }

    public boolean isConfigured() {
        return !scannerUrl.isBlank();
    }
}
