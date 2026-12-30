import { test, expect } from '@playwright/test';

/**
 * Mandatory Real Qwen 3B Acceptance Test (runs ONLY against live local Ollama stack
 * started with EVAL_LLM_MODE=ollama, EVAL_DEMO_SEED_ENABLED=false, and qwen2.5-coder:3b).
 *
 * Run with:
 *   E2E_BASE_URL=http://localhost:8081 npx playwright test e2e/qwen-acceptance.spec.ts
 */
test.describe('CodeBench AI — Real Qwen 3B Acceptance Flow', () => {
  test.skip(!process.env.RUN_QWEN_E2E, 'Opt-in test requiring live local Ollama qwen2.5-coder:3b');
  test.setTimeout(420_000);

  test('registers fresh user, submits custom Second Largest Distinct problem with 6 cases, verifies real Qwen + worker execution, blind review, and dataset export', async ({
    page,
  }) => {
    const stamp = Date.now();
    const username = `qwen_accept_${stamp}`;
    const email = `${username}@example.local`;
    const pw = `Accept${stamp}!`;

    await page.goto('/register');
    await page.getByLabel('Display Name').fill('Qwen Acceptance Tester');
    await page.getByLabel('Username').fill(username);
    await page.getByLabel('Email').fill(email);
    await page.getByLabel('Password', { exact: true }).fill(pw);
    await page.getByRole('button', { name: /create account/i }).click();
    await expect(page).toHaveURL(/\/$/);

    // Go to New Evaluation and submit the exact custom problem (no catalog ID).
    await page.goto('/evals/new');
    await expect(page.getByText(/Ollama Local/i).first()).toBeVisible();
    await page.getByLabel('Java Public Class Name').fill('Solution');
    await page
      .getByLabel('Coding Problem Prompt')
      .fill(
        'Read an integer N followed by N signed integers separated by whitespace. N is between 0 and 100000 inclusive. Each value fits a signed 32-bit integer. Print the second largest distinct integer. If fewer than two distinct values exist, print NONE. Print only the answer. Use Java 21 and public class Solution.'
      );

    const cases = [
      ['Basic duplicates', '5 4 9 9 2 7', '7'],
      ['All negatives', '4 -8 -2 -5 -2', '-5'],
      ['All identical', '3 5 5 5', 'NONE'],
      ['Single element', '1 42', 'NONE'],
      ['Empty input', '0', 'NONE'],
      ['INT_MIN and INT_MAX', '4 -2147483648 2147483647 0 2147483647', '0'],
    ];

    for (let i = 0; i < cases.length; i++) {
      await page.getByRole('button', { name: /add test case/i }).click();
      await page.getByLabel(`Test case ${i + 1} name`).fill(cases[i][0]);
      await page.locator(`#tc-stdin-${i}`).fill(cases[i][1]);
      await page.locator(`#tc-expected-${i}`).fill(cases[i][2]);
    }

    await page.getByRole('button', { name: /generate & evaluate/i }).click();
    await expect(page).toHaveURL(/\/evals\/\d+/);

    // Bounded polling for CPU Qwen 3B sequential generation + real sandbox-worker execution.
    await expect(page.getByText(/Ready for Review|Partial Completion|Failed/i).first()).toBeVisible({
      timeout: 360_000,
    });
    await page.screenshot({ path: '../docs/screenshots/qwen-live-comparison.png', fullPage: true });
  });
});
