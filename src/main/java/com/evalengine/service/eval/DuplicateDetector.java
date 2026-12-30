package com.evalengine.service.eval;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Computes a deterministic SHA-256 fingerprint over whitespace-normalized source code
 * to disclose identical A/B candidates honestly without modifying model outputs.
 */
public final class DuplicateDetector {

    private DuplicateDetector() {
    }

    public static String normalizeForComparison(String sourceCode) {
        if (sourceCode == null || sourceCode.isBlank()) {
            return "";
        }
        return sourceCode
                .replace("\r\n", "\n")
                .replace('\r', '\n')
                .lines()
                .map(String::trim)
                .filter(line -> !line.isEmpty())
                .reduce((a, b) -> a + "\n" + b)
                .orElse("");
    }

    public static String sha256Normalized(String sourceCode) {
        String normalized = normalizeForComparison(sourceCode);
        if (normalized.isEmpty()) {
            return "";
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(normalized.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public static boolean areDuplicates(String codeA, String codeB) {
        String hashA = sha256Normalized(codeA);
        String hashB = sha256Normalized(codeB);
        return !hashA.isEmpty() && hashA.equals(hashB);
    }
}
