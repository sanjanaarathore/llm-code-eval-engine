package com.evalengine.service.eval;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * Exact, overflow-safe pass@k estimator using the unbiased Chen et al. (2021) formula:
 * pass@k = 1 - C(n - c, k) / C(n, k) when n >= k.
 *
 * <p>Uses multiplicative exact BigDecimal ratios to stay numerically stable for large n and k.
 * Example: n=5, c=2, k=2 yields 1 - C(3,2)/C(5,2) = 1 - 3/10 = 0.7.
 */
public final class PassAtKCalculator {

    private static final MathContext MC = new MathContext(16, RoundingMode.HALF_UP);

    private PassAtKCalculator() {
    }

    /**
     * Computes pass@k for a single problem. Returns {@code null} when {@code n < k} or inputs are invalid.
     */
    public static Double estimate(int n, int c, int k) {
        if (k <= 0 || n <= 0 || c < 0 || c > n || n < k) {
            return null;
        }
        if (n - c < k) {
            return 1.0;
        }
        BigDecimal failProbability = BigDecimal.ONE;
        for (int i = 0; i < k; i++) {
            BigDecimal numerator = BigDecimal.valueOf(n - c - i);
            BigDecimal denominator = BigDecimal.valueOf(n - i);
            failProbability = failProbability.multiply(numerator, MC).divide(denominator, MC);
        }
        double value = BigDecimal.ONE.subtract(failProbability, MC).doubleValue();
        return Math.max(0.0, Math.min(1.0, Math.round(value * 1_000_000d) / 1_000_000d));
    }
}
