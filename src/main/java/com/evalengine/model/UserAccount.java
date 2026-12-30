package com.evalengine.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "users")
public class UserAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String username;

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "display_name", nullable = false, length = 120)
    private String displayName;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserRole role = UserRole.USER;

    @Column(name = "preferred_theme", nullable = false, length = 16)
    private String preferredTheme = "dark";

    @Column(name = "default_model_a", nullable = false, length = 120)
    private String defaultModelA = "demo-fast";

    @Column(name = "default_model_b", nullable = false, length = 120)
    private String defaultModelB = "demo-readable";

    @Column(name = "default_temperature_a", nullable = false)
    private double defaultTemperatureA = 0.2;

    @Column(name = "default_temperature_b", nullable = false)
    private double defaultTemperatureB = 0.8;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public UserRole getRole() { return role; }
    public void setRole(UserRole role) { this.role = role; }
    public String getPreferredTheme() { return preferredTheme; }
    public void setPreferredTheme(String preferredTheme) { this.preferredTheme = preferredTheme; }
    public String getDefaultModelA() { return defaultModelA; }
    public void setDefaultModelA(String defaultModelA) { this.defaultModelA = defaultModelA; }
    public String getDefaultModelB() { return defaultModelB; }
    public void setDefaultModelB(String defaultModelB) { this.defaultModelB = defaultModelB; }
    public double getDefaultTemperatureA() { return defaultTemperatureA; }
    public void setDefaultTemperatureA(double defaultTemperatureA) { this.defaultTemperatureA = defaultTemperatureA; }
    public double getDefaultTemperatureB() { return defaultTemperatureB; }
    public void setDefaultTemperatureB(double defaultTemperatureB) { this.defaultTemperatureB = defaultTemperatureB; }
    public Instant getCreatedAt() { return createdAt; }
}
