package com.evalengine.dto;

import com.evalengine.model.UserAccount;
import com.evalengine.model.UserRole;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank @Size(min = 3, max = 64)
            @Pattern(regexp = "^[A-Za-z0-9_.-]+$", message = "may only contain letters, digits, underscores, dots, and hyphens")
            String username,
            @NotBlank @Email @Size(max = 255)
            String email,
            @NotBlank @Size(min = 2, max = 120)
            String displayName,
            @NotBlank @Size(min = 8, max = 128, message = "must be between 8 and 128 characters")
            String password
    ) {
    }

    public record LoginRequest(
            @NotBlank @Size(max = 255) String username,
            @NotBlank @Size(max = 128) String password
    ) {
    }

    public record UpdatePreferencesRequest(
            @Size(min = 2, max = 120) String displayName,
            @Pattern(regexp = "dark|light", message = "must be dark or light") String preferredTheme,
            @Size(max = 120) String defaultModelA,
            @Size(max = 120) String defaultModelB,
            @DecimalMin("0.0") @DecimalMax("2.0") Double defaultTemperatureA,
            @DecimalMin("0.0") @DecimalMax("2.0") Double defaultTemperatureB
    ) {
    }

    public record UserProfileResponse(
            Long id,
            String username,
            String email,
            String displayName,
            UserRole role,
            String preferredTheme,
            String defaultModelA,
            String defaultModelB,
            double defaultTemperatureA,
            double defaultTemperatureB,
            Instant createdAt
    ) {
        public static UserProfileResponse from(UserAccount user) {
            return new UserProfileResponse(
                    user.getId(),
                    user.getUsername(),
                    user.getEmail(),
                    user.getDisplayName(),
                    user.getRole(),
                    user.getPreferredTheme(),
                    user.getDefaultModelA(),
                    user.getDefaultModelB(),
                    user.getDefaultTemperatureA(),
                    user.getDefaultTemperatureB(),
                    user.getCreatedAt()
            );
        }
    }
}
