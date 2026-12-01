package com.evalengine.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateEvalRequest(
        @NotBlank String prompt,
        @NotBlank @Size(max = 255)
        @Pattern(regexp = "\\p{javaJavaIdentifierStart}\\p{javaJavaIdentifierPart}*",
                message = "must be a simple Java class name")
        String className
) {
}
