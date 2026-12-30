import { expect, test } from '@playwright/test';
import path from 'node:path';

const SCREENSHOTS_DIR = path.resolve(process.cwd(), '../docs/screenshots');

test('full end-to-end workflow and real screenshot capture', async ({ page }) => {
  const consoleErrors: string[] = [];
  const failedRequests: string[] = [];

  page.on('console', (msg) => {
    if (msg.type() === 'error') {
      const text = msg.text();
      // Ignore browser-logged 401 from intentional unauthenticated /api/v1/auth/me checks.
      if (!text.includes('status of 401')) {
        consoleErrors.push(text);
      }
    }
  });
  page.on('response', (res) => {
    // Ignore expected initial 401 from /api/v1/auth/me before signing in.
    if (res.status() >= 400 && !(res.status() === 401 && res.url().includes('/api/v1/auth/me'))) {
      failedRequests.push(`${res.status()} ${res.url()}`);
    }
  });

  const uniqueUser = `e2e_${Date.now().toString().slice(-6)}`;

  // 1. Verify protected route redirects to login
  await page.goto('/');
  await expect(page).toHaveURL(/\/login/);

  // 2. Register a fresh user account
  await page.getByRole('link', { name: /create account/i }).click();
  await expect(page).toHaveURL(/\/register/);
  await page.getByLabel('Display Name').fill('Sanjana Kumari');
  await page.getByLabel('Username').fill(uniqueUser);
  await page.getByLabel('Email').fill(`${uniqueUser}@example.com`);
  await page.getByLabel('Password', { exact: true }).fill('EvalEngine2026!');
  await page.getByRole('button', { name: /create account/i }).click();
  await expect(page).toHaveURL(/\/$/);
  await expect(page.getByRole('heading', { name: 'Dashboard' })).toBeVisible();

  // 3. Create 4 evaluations (3 reviewed with A/B/TIE distribution, 1 left pending)
  const problems = [
    { id: 'sum-integers', className: 'SumIntegers', review: 'A', readability: 5, efficiency: 5, rationale: 'Closed-form Gauss formula runs in O(1) time without iterating up to N.' },
    { id: 'fibonacci', className: 'FibonacciSolver', review: 'A', readability: 5, efficiency: 5, rationale: 'Iterative constant-space loop avoids recursion stack depth and HashMap allocations.' },
    { id: 'palindrome', className: 'PalindromeChecker', review: 'B', readability: 5, efficiency: 4, rationale: 'Regex normalization plus StringBuilder reverse is concise and very easy to audit.' },
    { id: 'binary-search', className: 'BinarySearchDemo', review: null, readability: 4, efficiency: 4, rationale: '' },
  ];

  let firstEvalUrl = '';

  for (let i = 0; i < problems.length; i++) {
    const p = problems[i];
    await page.getByRole('link', { name: /new evaluation/i }).first().click();
    await expect(page).toHaveURL(/\/evals\/new/);
    await page.getByLabel('Example Problem Catalog').selectOption(p.id);
    await expect(page.getByLabel('Java Public Class Name')).toHaveValue(p.className);

    if (i === 0) {
      await page.waitForTimeout(300);
      await page.screenshot({ path: path.join(SCREENSHOTS_DIR, 'new-evaluation.png'), fullPage: true });
    }

    await page.getByRole('button', { name: /generate & evaluate/i }).click();
    await expect(page).toHaveURL(/\/evals\/\d+/);
    if (i === 0) firstEvalUrl = page.url();

    // Wait until evaluation finishes compiling & running inside the isolated sandbox-worker container.
    await expect(page.getByText('Ready for Review')).toBeVisible({ timeout: 30_000 });
    await expect(page.getByText('Passed').first()).toBeVisible();

    if (i === 0) {
      // Wait for transient "Evaluation queued" toast to clear for a clean screenshot.
      const toastClose = page.getByRole('button', { name: 'Dismiss notification' });
      if (await toastClose.count()) {
        await toastClose.first().click();
      }
      await page.waitForTimeout(400);
      await page.screenshot({ path: path.join(SCREENSHOTS_DIR, 'code-comparison.png'), fullPage: true });
    }

    if (p.review) {
      await page.getByRole('radio', { name: `Prefer Solution ${p.review}` }).click();
      await page.getByRole('radiogroup', { name: 'Readability' }).getByRole('radio', { name: String(p.readability) }).click();
      await page.getByRole('radiogroup', { name: 'Efficiency' }).getByRole('radio', { name: String(p.efficiency) }).click();
      await page.getByLabel('Written Rationale').fill(p.rationale);
      if (i === 0) {
        await page.locator('form').last().scrollIntoViewIfNeeded();
        await page.screenshot({ path: path.join(SCREENSHOTS_DIR, 'human-review.png') });
      }
      await page.getByRole('button', { name: /submit review/i }).click();
      await expect(page.getByText('Completed Human Review')).toBeVisible();
    }
  }

  // 4. Dashboard screenshot with real persisted metrics
  await page.getByRole('link', { name: 'Dashboard' }).click();
  await expect(page).toHaveURL(/\/$/);
  await expect(page.getByText('4').first()).toBeVisible();
  const dashToast = page.getByRole('button', { name: 'Dismiss notification' });
  while (await dashToast.count()) {
    await dashToast.first().click();
  }
  await page.waitForTimeout(400);
  await page.screenshot({ path: path.join(SCREENSHOTS_DIR, 'dashboard.png'), fullPage: true });

  // 5. History screenshot
  await page.getByRole('link', { name: 'History' }).click();
  await expect(page).toHaveURL(/\/history/);
  await expect(page.getByText('BinarySearchDemo')).toBeVisible();
  await page.waitForTimeout(300);
  await page.screenshot({ path: path.join(SCREENSHOTS_DIR, 'history.png'), fullPage: true });

  // 6. Analytics screenshot
  await page.getByRole('link', { name: 'Analytics' }).click();
  await expect(page).toHaveURL(/\/analytics/);
  await expect(page.getByText('Per-Model Statistics')).toBeVisible();
  await page.waitForTimeout(500);
  await page.screenshot({ path: path.join(SCREENSHOTS_DIR, 'analytics.png'), fullPage: true });

  // 7. Datasets preview + verify real JSONL download
  await page.getByRole('link', { name: 'Datasets' }).click();
  await expect(page).toHaveURL(/\/datasets/);
  await expect(page.getByText('Valid JSONL')).toBeVisible();
  await page.waitForTimeout(400);
  await page.screenshot({ path: path.join(SCREENSHOTS_DIR, 'datasets.png'), fullPage: true });

  const [download] = await Promise.all([
    page.waitForEvent('download'),
    page.getByRole('button', { name: /download dpo jsonl/i }).click(),
  ]);
  const stream = await download.createReadStream();
  let content = '';
  for await (const chunk of stream!) content += chunk.toString('utf8');
  const lines = content.trim().split('\n');
  expect(lines.length).toBe(3);
  for (const line of lines) {
    const parsed = JSON.parse(line) as Record<string, unknown>;
    expect(parsed.prompt).toBeTruthy();
    expect(parsed.chosen).toBeTruthy();
    expect(parsed.rejected).toBeTruthy();
  }

  // 8. Mobile responsive view screenshot
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto(firstEvalUrl);
  await expect(page.getByText('Solution A', { exact: true })).toBeVisible();
  await page.waitForTimeout(500);
  await page.screenshot({ path: path.join(SCREENSHOTS_DIR, 'mobile-view.png'), fullPage: true });

  // 9. Log out and verify protected route redirects
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/settings');
  await expect(page.getByText('Runtime & Connectivity Status')).toBeVisible();
  await page.getByRole('button', { name: /sign out/i }).click();
  await expect(page).toHaveURL(/\/login/);
  await page.goto('/history');
  await expect(page).toHaveURL(/\/login/);

  expect(consoleErrors).toEqual([]);
  expect(failedRequests).toEqual([]);
});
