package com.evalengine.service.auth;

import com.evalengine.config.AppProperties;
import com.evalengine.dto.AuthDtos;
import com.evalengine.model.UserAccount;
import com.evalengine.model.UserRole;
import com.evalengine.repository.UserAccountRepository;
import com.evalengine.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;

@Service
public class AuthService {

    private final UserAccountRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final AppProperties properties;

    public AuthService(UserAccountRepository users,
                       PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager,
                       SecurityContextRepository securityContextRepository,
                       AppProperties properties) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.properties = properties;
    }

    @Transactional
    public AuthDtos.UserProfileResponse register(AuthDtos.RegisterRequest request,
                                                 HttpServletRequest servletRequest,
                                                 HttpServletResponse servletResponse) {
        String username = request.username().trim().toLowerCase(Locale.ROOT);
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByUsernameIgnoreCase(username)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username is already taken.");
        }
        if (users.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered.");
        }

        var user = new UserAccount();
        user.setUsername(username);
        user.setEmail(email);
        user.setDisplayName(request.displayName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(UserRole.USER);
        if (properties.llm() != null) {
            user.setDefaultModelA(properties.llm().modelA());
            user.setDefaultModelB(properties.llm().modelB());
        }
        var saved = users.save(user);

        // Save authenticated context directly without re-running BCrypt inside the transaction.
        var principal = new UserPrincipal(saved);
        var auth = UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, servletRequest, servletResponse);
        return AuthDtos.UserProfileResponse.from(saved);
    }

    public AuthDtos.UserProfileResponse login(AuthDtos.LoginRequest request,
                                              HttpServletRequest servletRequest,
                                              HttpServletResponse servletResponse) {
        Authentication auth = authenticateAndSaveSession(
                request.username().trim(), request.password(), servletRequest, servletResponse);
        var principal = (UserPrincipal) auth.getPrincipal();
        var user = users.findById(principal.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found."));
        return AuthDtos.UserProfileResponse.from(user);
    }

    public void logout(HttpServletRequest servletRequest, HttpServletResponse servletResponse) {
        var session = servletRequest.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        var clearCookie = new jakarta.servlet.http.Cookie("EVALENGINE_SESSION", "");
        clearCookie.setPath("/");
        clearCookie.setHttpOnly(true);
        clearCookie.setMaxAge(0);
        clearCookie.setAttribute("SameSite", "Lax");
        if (servletRequest.isSecure()) {
            clearCookie.setSecure(true);
        }
        servletResponse.addCookie(clearCookie);
    }

    @Transactional(readOnly = true)
    public AuthDtos.UserProfileResponse currentProfile(UserPrincipal principal) {
        var user = users.findById(principal.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found."));
        return AuthDtos.UserProfileResponse.from(user);
    }

    @Transactional
    public AuthDtos.UserProfileResponse updatePreferences(UserPrincipal principal,
                                                          AuthDtos.UpdatePreferencesRequest request) {
        var user = users.findById(principal.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found."));
        if (request.displayName() != null && !request.displayName().isBlank()) {
            user.setDisplayName(request.displayName().trim());
        }
        if (request.preferredTheme() != null && !request.preferredTheme().isBlank()) {
            user.setPreferredTheme(request.preferredTheme());
        }
        if (request.defaultModelA() != null && !request.defaultModelA().isBlank()) {
            user.setDefaultModelA(request.defaultModelA().trim());
        }
        if (request.defaultModelB() != null && !request.defaultModelB().isBlank()) {
            user.setDefaultModelB(request.defaultModelB().trim());
        }
        if (request.defaultTemperatureA() != null) {
            user.setDefaultTemperatureA(request.defaultTemperatureA());
        }
        if (request.defaultTemperatureB() != null) {
            user.setDefaultTemperatureB(request.defaultTemperatureB());
        }
        return AuthDtos.UserProfileResponse.from(users.save(user));
    }

    private Authentication authenticateAndSaveSession(String username, String password,
                                                      HttpServletRequest request,
                                                      HttpServletResponse response) {
        var token = UsernamePasswordAuthenticationToken.unauthenticated(username, password);
        Authentication auth = authenticationManager.authenticate(token);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
        return auth;
    }
}
