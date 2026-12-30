package com.evalengine.service.sandbox;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Shared output normalization policy for test-case correctness evaluation.
 *
 * <p>Policy (NORMALIZED): converts CRLF/CR to LF, trims trailing horizontal whitespace per line,
 * and drops trailing blank lines. Leading indentation and internal spacing are preserved.
 */
public final class OutputComparator {

    public static final String POLICY_DESCRIPTION =
            "NORMALIZED: converts CRLF/CR to LF, trims trailing spaces/tabs per line, and removes trailing blank lines. Leading indentation and internal spacing are preserved.";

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
        return normalize(expected).equals(normalize(actual));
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
