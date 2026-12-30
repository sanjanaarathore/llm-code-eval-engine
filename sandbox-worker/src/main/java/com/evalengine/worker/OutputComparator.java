package com.evalengine.worker;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Normalizes program output for deterministic test-case comparison.
 *
 * <p>Policy (NORMALIZED mode):
 * <ul>
 *   <li>Convert CRLF and CR line endings to LF.</li>
 *   <li>Trim trailing horizontal whitespace (spaces/tabs) on each line.</li>
 *   <li>Remove trailing blank lines at the end of output.</li>
 * </ul>
 * Leading indentation and internal spacing are preserved so formatting bugs remain detectable.
 */
public final class OutputComparator {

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
