package com.evalengine.security;

import com.evalengine.repository.UserAccountRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserAccountRepository users;

    public CustomUserDetailsService(UserAccountRepository users) {
        this.users = users;
    }

    @Override
    public UserDetails loadUserByUsername(String identifier) throws UsernameNotFoundException {
        String trimmed = identifier == null ? "" : identifier.trim();
        var account = users.findByUsernameIgnoreCase(trimmed)
                .or(() -> users.findByEmailIgnoreCase(trimmed))
                .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials."));
        return new UserPrincipal(account);
    }
}
