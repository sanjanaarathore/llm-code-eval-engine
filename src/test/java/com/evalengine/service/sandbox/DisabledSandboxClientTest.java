package com.evalengine.service.sandbox;

import com.evalengine.config.AppProperties;
import com.evalengine.model.CorrectnessStatus;
import com.evalengine.service.llm.DemoProblemCatalog;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DisabledSandboxClientTest {

    private AppProperties props(String mode) {
        return new AppProperties(
                "1.0.0",
                new AppProperties.LlmProperties("mock", "https://api.openai.com/v1/chat/completions", "", false,
                        "demo-fast", "demo-readable", "demo-fast,demo-readable", 1, 100, 30, 1, 1536, "strategy"),
                new AppProperties.SandboxProperties(mode, "http://sandbox-worker:8090", "", 5, 5, 65536, 4),
                new AppProperties.CorsProperties(""),
                new AppProperties.RateLimitProperties(false, 20, 30),
                new AppProperties.DemoProperties(false, "", "", "", "", "", "")
        );
    }

    @Test
    void disabledModeNeverExecutesArbitraryCode() {
        var client = new DisabledSandboxClient(props("disabled"));
        var res = client.execute("public class Hack { public static void main(String[] a){ System.exit(0); } }", "Hack", List.of());
        assertFalse(res.compiled());
        assertFalse(res.executionSucceeded());
        assertFalse(res.passed());
        assertEquals(CorrectnessStatus.EXECUTION_UNAVAILABLE, res.correctnessStatus());
        assertFalse(client.checkHealth().available());
    }

    @Test
    void demoOnlyModeVerifiesTrustedFixtureHashWithoutExecutingOnHost() {
        var client = new DisabledSandboxClient(props("demo-only"));
        var p = DemoProblemCatalog.all().getFirst();
        var trustedSource = p.renderA(p.className());
        assertTrue(DemoProblemCatalog.isTrustedDemoSource(trustedSource, p.className()));

        var res = client.execute(trustedSource, p.className(), p.defaultTestCases());
        assertEquals(CorrectnessStatus.EXECUTION_UNAVAILABLE, res.correctnessStatus());
        assertTrue(res.errorMessage().contains("SHA-256"));
    }
}
