package com.evalengine.service.sandbox;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CodeExtractorTest {

    private final CodeExtractor extractor = new CodeExtractor();

    @Test
    void extractsJavaFenceFromSurroundingProse() {
        assertEquals("public class Main {}",
                extractor.extract("Here is the solution:\n```java\npublic class Main {}\n```\nDone."));
    }

    @Test
    void extractsUnlabeledFenceWithWindowsLineEndings() {
        assertEquals("class Main {}", extractor.extract("```\r\nclass Main {}\r\n```\r\n"));
    }

    @Test
    void acceptsAlreadyPlainJava() {
        assertEquals("class Main {}", extractor.extract("  class Main {}\n"));
    }

    @Test
    void prefersJavaFenceOverEarlierUnlabeledBlock() {
        assertEquals("class Main {}", extractor.extract(
                "```\nexample\n```\n\n```JAVA\nclass Main {}\n```"));
    }

    @Test
    void handlesNullAndBlankSafely() {
        assertEquals("", extractor.extract(null));
        assertEquals("", extractor.extract("   \n  "));
    }
}
