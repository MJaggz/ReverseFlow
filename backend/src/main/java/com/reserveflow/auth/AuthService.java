package com.reserveflow.auth;

import com.reserveflow.shared.ApiConflictException;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final TokenService tokenService;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager, TokenService tokenService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.tokenService = tokenService;
    }

    @Transactional
    public User register(String email, String password) {
        String normalizedEmail = normalizeEmail(email);
        if (userRepository.findByEmail(normalizedEmail).isPresent()) {
            throw new ApiConflictException("An account with that email already exists");
        }
        return userRepository.save(new User(
                UUID.randomUUID(), normalizedEmail, passwordEncoder.encode(password), UserRole.USER));
    }

    @Transactional(readOnly = true)
    public String login(String email, String password) {
        String normalizedEmail = normalizeEmail(email);
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizedEmail, password));
        return tokenService.issue(userRepository.findByEmail(normalizedEmail).orElseThrow());
    }

    @Transactional(readOnly = true)
    public User registeredUser(String email) {
        return userRepository.findByEmail(normalizeEmail(email))
                .orElseThrow(() -> new ApiConflictException("Invalid credentials"));
    }

    public String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
