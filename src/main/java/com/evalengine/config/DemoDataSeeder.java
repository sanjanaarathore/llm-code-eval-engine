package com.evalengine.config;

import com.evalengine.dto.CreateEvalRequest;
import com.evalengine.dto.SubmitReviewRequest;
import com.evalengine.model.EvalTask;
import com.evalengine.model.EvalTaskStatus;
import com.evalengine.model.UserAccount;
import com.evalengine.model.UserRole;
import com.evalengine.repository.EvalTaskRepository;
import com.evalengine.repository.UserAccountRepository;
import com.evalengine.security.UserPrincipal;
import com.evalengine.service.eval.EvalOrchestrationService;
import com.evalengine.service.eval.ReviewService;
import com.evalengine.service.llm.DemoProblemCatalog;
import com.evalengine.service.llm.LlmClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Seeds optional local demonstration accounts and realistic synthetic evaluations ONLY when
 * {@code eval.demo.seed-enabled=true} and passwords are provided via environment variables.
 * Never embeds hardcoded production credentials.
 */
@Component
public class DemoDataSeeder {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final AppProperties properties;
    private final UserAccountRepository users;
    private final EvalTaskRepository tasks;
    private final PasswordEncoder passwordEncoder;
    private final EvalOrchestrationService orchestration;
    private final ReviewService reviews;
    private final LlmClient llmClient;

    public DemoDataSeeder(AppProperties properties,
                          UserAccountRepository users,
                          EvalTaskRepository tasks,
                          PasswordEncoder passwordEncoder,
                          EvalOrchestrationService orchestration,
                          ReviewService reviews,
                          LlmClient llmClient) {
        this.properties = properties;
        this.users = users;
        this.tasks = tasks;
        this.passwordEncoder = passwordEncoder;
        this.orchestration = orchestration;
        this.reviews = reviews;
        this.llmClient = llmClient;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Order(20)
    public void seedIfEnabled() {
        var demo = properties.demo();
        if (demo == null || !demo.seedEnabled()) {
            return;
        }
        // Strictly block synthetic users, evaluations, and reviews in real inference modes (OLLAMA and LIVE),
        // even if EVAL_DEMO_SEED_ENABLED is accidentally turned on.
        if (llmClient.executionMode() != com.evalengine.model.ExecutionMode.DEMO) {
            log.info("Skipping demo data seeding because execution mode is {} (only allowed in DEMO mode).",
                    llmClient.executionMode());
            return;
        }
        UserAccount demoUser = ensureAccount(demo.userUsername(), demo.userEmail(), "Demo Developer",
                demo.userPassword(), UserRole.USER);
        UserAccount reviewerUser = ensureAccount(demo.reviewerUsername(), demo.reviewerEmail(), "Demo Reviewer",
                demo.reviewerPassword(), UserRole.REVIEWER);

        if (demoUser == null || tasks.count() > 0) {
            return;
        }

        var problems = DemoProblemCatalog.all();
        if (problems.size() < 4) {
            return;
        }

        // Seed 5 realistic demo evaluations (3 reviewed, 2 waiting in review queue) using the configured sandbox.
        var reviewerPrincipal = new UserPrincipal(reviewerUser != null ? reviewerUser : demoUser);
        seedReviewed(demoUser, reviewerPrincipal, problems.get(0), "A", 5, 5, 5, 5,
                "Closed-form Gauss formula runs in O(1) time and avoids iterating across large N.");
        seedReviewed(demoUser, reviewerPrincipal, problems.get(1), "A", 5, 5, 5, 4,
                "Iterative constant-space loop eliminates recursion stack risk and HashMap overhead.");
        seedReviewed(demoUser, reviewerPrincipal, problems.get(4), "B", 5, 4, 5, 5,
                "Regex cleanup plus StringBuilder reverse is concise and very easy to audit for simple inputs.");
        seedPending(demoUser, problems.get(6));
        seedPending(demoUser, problems.get(9));
        log.info("Seeded 5 local demonstration evaluations (3 reviewed, 2 pending review).");
    }

    private UserAccount ensureAccount(String username, String email, String displayName,
                                      String rawPassword, UserRole role) {
        if (username == null || username.isBlank() || rawPassword == null || rawPassword.isBlank()) {
            return users.findByUsernameIgnoreCase(username == null ? "" : username.trim()).orElse(null);
        }
        return users.findByUsernameIgnoreCase(username.trim()).orElseGet(() -> {
            var account = new UserAccount();
            account.setUsername(username.trim());
            account.setEmail(email.trim().toLowerCase());
            account.setDisplayName(displayName);
            account.setPasswordHash(passwordEncoder.encode(rawPassword));
            account.setRole(role);
            account.setDefaultModelA(properties.llm().modelA());
            account.setDefaultModelB(properties.llm().modelB());
            log.info("Seeded local demo account '{}' with role {}.", username.trim(), role);
            return users.save(account);
        });
    }

    private void seedReviewed(UserAccount owner, UserPrincipal reviewer, DemoProblemCatalog.DemoProblem p,
                              String preferred, int r, int e, int c, int m, String rationale) {
        try {
            EvalTask task = orchestration.evaluateNow(new CreateEvalRequest(
                    p.prompt(), p.className(), p.id(),
                    properties.llm().modelA(), properties.llm().modelB(),
                    0.2, 0.8, p.defaultTestCases()), owner.getId());
            if (task.getStatus() == EvalTaskStatus.EVALUATED) {
                reviews.submit(task.getId(), new SubmitReviewRequest(preferred, r, e, c, m, rationale), reviewer);
            }
        } catch (Exception ex) {
            log.warn("Skipped demo seed evaluation '{}': {}", p.id(), ex.getMessage());
        }
    }

    private void seedPending(UserAccount owner, DemoProblemCatalog.DemoProblem p) {
        try {
            orchestration.evaluateNow(new CreateEvalRequest(
                    p.prompt(), p.className(), p.id(),
                    properties.llm().modelA(), properties.llm().modelB(),
                    0.2, 0.8, p.defaultTestCases()), owner.getId());
        } catch (Exception ex) {
            log.warn("Skipped pending demo seed evaluation '{}': {}", p.id(), ex.getMessage());
        }
    }
}
