package com.evalengine.service.eval;

import javax.lang.model.SourceVersion;
import java.util.Set;
import java.util.regex.Pattern;

/** Central validator for standalone Java 21 entry-point class names. */
public final class JavaClassNameValidator {

    private static final Pattern ASCII_IDENTIFIER = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{0,63}$");
    private static final Set<String> RESTRICTED_IDENTIFIERS = Set.of(
            "_", "var", "yield", "record", "sealed", "permits"
    );

    private JavaClassNameValidator() {
    }

    public static boolean isValid(String className) {
        return className != null
                && ASCII_IDENTIFIER.matcher(className).matches()
                && SourceVersion.isIdentifier(className)
                && !SourceVersion.isKeyword(className, SourceVersion.RELEASE_21)
                && !RESTRICTED_IDENTIFIERS.contains(className);
    }
}
