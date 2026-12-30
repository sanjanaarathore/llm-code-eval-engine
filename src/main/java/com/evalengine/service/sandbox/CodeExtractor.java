package com.evalengine.service.sandbox;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Extracts standalone source code from plain or Markdown-formatted model output
 * while detecting empty, truncated, or ambiguous multi-block responses.
 */
@Service
public class CodeExtractor {

    private static final Pattern FENCED_BLOCK = Pattern.compile(
            "(?im)^[\\t ]*```[\\t ]*([A-Za-z0-9_+\\-]*)?[\\t ]*\\R([\\s\\S]*?)^[\\t ]*```[\\t ]*$");
    private static final Pattern OPENING_FENCE = Pattern.compile("(?im)^[\\t ]*```");

    public record ExtractionOutcome(
            boolean success,
            String code,
            String failureReason,
            boolean ambiguous
    ) {
    }

    /** Returns the first matching code fence, first unlabeled fence, or trimmed input. */
    public String extract(String rawOutput) {
        return extractChecked(rawOutput, "java").code();
    }

    public ExtractionOutcome extractChecked(String rawOutput, String language) {
        if (rawOutput == null || rawOutput.isBlank()) {
            return new ExtractionOutcome(false, "", "Model returned an empty response.", false);
        }

        String lang = language == null ? "java" : language.trim().toLowerCase();
        var matcher = FENCED_BLOCK.matcher(rawOutput);
        List<String> matchingLangBlocks = new ArrayList<>();
        List<String> unlabeledBlocks = new ArrayList<>();

        while (matcher.find()) {
            String tag = matcher.group(1) == null ? "" : matcher.group(1).trim().toLowerCase();
            String body = matcher.group(2).strip();
            if (body.isEmpty()) {
                continue;
            }
            if (matchesLanguageTag(tag, lang)) {
                matchingLangBlocks.add(body);
            } else if (tag.isEmpty()) {
                unlabeledBlocks.add(body);
            }
        }

        if (!matchingLangBlocks.isEmpty()) {
            return new ExtractionOutcome(true, matchingLangBlocks.getFirst(), null, matchingLangBlocks.size() > 1);
        }
        if (!unlabeledBlocks.isEmpty()) {
            return new ExtractionOutcome(true, unlabeledBlocks.getFirst(), null, unlabeledBlocks.size() > 1);
        }

        // Detect unclosed Markdown fence (typically truncated generation).
        if (OPENING_FENCE.matcher(rawOutput).find()) {
            return new ExtractionOutcome(false, "",
                    "Response contains an unclosed Markdown code fence (likely truncated output).", false);
        }

        String trimmed = rawOutput.strip();
        if ("java".equals(lang) && !trimmed.contains("class ")) {
            return new ExtractionOutcome(false, trimmed,
                    "Response does not contain a Java class declaration.", false);
        }
        return new ExtractionOutcome(true, trimmed, null, false);
    }

    private static boolean matchesLanguageTag(String tag, String lang) {
        if (tag.isEmpty()) return false;
        return switch (lang) {
            case "java" -> tag.equals("java");
            case "python" -> tag.equals("python") || tag.equals("py") || tag.equals("python3");
            case "cpp" -> tag.equals("cpp") || tag.equals("c++") || tag.equals("cc") || tag.equals("cxx");
            case "javascript" -> tag.equals("javascript") || tag.equals("js") || tag.equals("node");
            case "go" -> tag.equals("go") || tag.equals("golang");
            default -> tag.equals(lang);
        };
    }
}
