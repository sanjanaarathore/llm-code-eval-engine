package com.evalengine.service.sandbox;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Shared output comparison policy for test-case correctness evaluation.
 *
 * <ul>
 *   <li>{@code EXACT}: exact UTF-8 string equality (CRLF converted to LF only if needed — exact preserves trailing whitespace and newlines).</li>
 *   <li>{@code NORMALIZED} (default): converts CRLF/CR to LF, trims trailing horizontal whitespace per line, and removes trailing blank lines. Leading indentation and internal spacing are preserved.</li>
 *   <li>{@code NUMERIC_TOLERANCE}: compares whitespace-separated numeric tokens within an explicit tolerance (default 1e-6).</li>
 * </ul>
 */
public final class OutputComparator {

    public enum ComparisonMode {
        EXACT, NORMALIZED, NUMERIC_TOLERANCE
    }

    public static final String POLICY_DESCRIPTION =
            "NORMALIZED (default): converts CRLF/CR to LF, trims trailing spaces/tabs per line, and removes trailing blank lines. Leading indentation and internal spacing are preserved. Also supports EXACT and NUMERIC_TOLERANCE per test case.";

    private OutputComparator() {
    }

    public static String normalize(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        String lf = value.replace("\r\n", "\n").replace('\r', '\n');
        String trimmedLines = Arrays.stream(lf.split("\n", -1))
                .map(OutputComparator::trimTrailingHorizontal)
                .collect(Collectors.joining("\n"));
        int end = trimmedLines.length();
        while (end > 0 && trimmedLines.charAt(end - 1) == '\n') {
            end--;
        }
        return trimmedLines.substring(0, end);
    }

    public static boolean matches(String expected, String actual) {
        return matches(expected, actual, ComparisonMode.NORMALIZED, null);
    }

    public static boolean matches(String expected, String actual, ComparisonMode mode, Double tolerance) {
        String exp = expected == null ? "" : expected;
        String act = actual == null ? "" : actual;
        ComparisonMode effective = mode == null ? ComparisonMode.NORMALIZED : mode;
        return switch (effective) {
            case EXACT -> exp.equals(act);
            case NORMALIZED -> normalize(exp).equals(normalize(act));
            case NUMERIC_TOLERANCE -> matchesNumeric(exp, act, tolerance == null ? 1e-6 : Math.max(0.0, tolerance));
        };
    }

    private static boolean matchesNumeric(String expected, String actual, double tol) {
        String normExp = normalize(expected);
        String normAct = normalize(actual);
        if (normExp.isEmpty() && normAct.isEmpty()) {
            return true;
        }
        if (normExp.isEmpty() || normAct.isEmpty()) {
            return false;
        }
        String[] expTokens = normExp.trim().split("\\s+");
        String[] actTokens = normAct.trim().split("\\s+");
        if (expTokens.length != actTokens.length) {
            return false;
        }
        for (int i = 0; i < expTokens.length; i++) {
            try {
                double e = Double.parseDouble(expTokens[i]);
                double a = Double.parseDouble(actTokens[i]);
                if (Double.isNaN(e) || Double.isNaN(a) || Double.isInfinite(e) || Double.isInfinite(a)) {
                    if (!expTokens[i].equals(actTokens[i])) return false;
                } else if (Math.abs(e - a) > tol) {
                    return false;
                }
            } catch (NumberFormatException ignored) {
                if (!expTokens[i].equals(actTokens[i])) {
                    return false;
                }
            }
        }
        return true;
    }

    private static String trimTrailingHorizontal(String line) {
        int end = line.length();
        while (end > 0) {
            char ch = line.charAt(end - 1);
            if (ch == ' ' || ch == '\t') {
                end--;
            } else {
                break;
            }
        }
        return line.substring(0, end);
    }
}
