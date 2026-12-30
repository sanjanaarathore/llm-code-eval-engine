package com.evalengine.service.sandbox;

import org.springframework.stereotype.Service;

import java.util.regex.Pattern;

/** Extracts Java source from plain or Markdown-formatted model output. */
@Service
public class CodeExtractor {

    private static final Pattern FENCED_BLOCK = Pattern.compile(
            "(?im)^[\\t ]*```[\\t ]*(java)?[\\t ]*\\R([\\s\\S]*?)^[\\t ]*```[\\t ]*$");

    /** Returns the first Java fence, the first unlabeled fence, or the trimmed input in that order. */
    public String extract(String rawOutput) {
        if (rawOutput == null || rawOutput.isBlank()) {
            return "";
        }
        var matcher = FENCED_BLOCK.matcher(rawOutput);
        String firstUnlabeledBlock = null;
        while (matcher.find()) {
            if (matcher.group(1) != null) {
                return matcher.group(2).strip();
            }
            if (firstUnlabeledBlock == null) {
                firstUnlabeledBlock = matcher.group(2).strip();
            }
        }
        return firstUnlabeledBlock == null ? rawOutput.strip() : firstUnlabeledBlock;
    }
}
