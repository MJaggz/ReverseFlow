package com.reserveflow.auth;

import com.reserveflow.auth.AuthDtos.AuthRequest;
import com.reserveflow.auth.AuthDtos.AuthResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService authService;
    private final TokenService tokenService;

    public AuthController(AuthService authService, TokenService tokenService) {
        this.authService = authService;
        this.tokenService = tokenService;
    }

    @PostMapping("/register")
    ResponseEntity<AuthResponse> register(@Valid @RequestBody AuthRequest request) {
        User user = authService.register(request.email(), request.password());
        return ResponseEntity.status(HttpStatus.CREATED).body(
                new AuthResponse(tokenService.issue(user), "Bearer", user.getId(), user.getEmail()));
    }

    @PostMapping("/login")
    AuthResponse login(@Valid @RequestBody AuthRequest request) {
        String normalizedEmail = authService.normalizeEmail(request.email());
        String token = authService.login(normalizedEmail, request.password());
        User user = authService.registeredUser(normalizedEmail);
        return new AuthResponse(token, "Bearer", user.getId(), user.getEmail());
    }
}
