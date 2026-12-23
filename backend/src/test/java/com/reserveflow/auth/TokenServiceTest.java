package com.reserveflow.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class TokenServiceTest {
    private final TokenService tokenService = new TokenService("unit-test-secret");

    @Test
    void issuedTokenRoundTripsPrincipalIdentityAndRole() {
        User user = new User(UUID.randomUUID(), "user@example.com", "hash", UserRole.ADMIN);

        ReserveFlowPrincipal principal = tokenService.parse(tokenService.issue(user));

        assertThat(principal.userId()).isEqualTo(user.getId());
        assertThat(principal.role()).isEqualTo(UserRole.ADMIN);
    }
}
