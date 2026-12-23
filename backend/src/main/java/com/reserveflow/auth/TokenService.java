package com.reserveflow.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class TokenService {
    private static final long TOKEN_LIFETIME_SECONDS = 3600;
    private final byte[] secret;

    public TokenService(@Value("${reserveflow.jwt-secret}") String secret) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }

    public String issue(User user) {
        long expiresAt = Instant.now().plusSeconds(TOKEN_LIFETIME_SECONDS).getEpochSecond();
        String payload = user.getId() + "." + user.getRole().name() + "." + expiresAt;
        return payload + "." + sign(payload);
    }

    public ReserveFlowPrincipal parse(String token) {
        String[] parts = token.split("\\.", -1);
        if (parts.length != 4) {
            throw new IllegalArgumentException("Malformed bearer token");
        }
        String payload = parts[0] + "." + parts[1] + "." + parts[2];
        if (!MessageDigest.isEqual(sign(payload).getBytes(StandardCharsets.UTF_8),
                parts[3].getBytes(StandardCharsets.UTF_8))) {
            throw new IllegalArgumentException("Invalid bearer token signature");
        }
        long expiresAt = Long.parseLong(parts[2]);
        if (Instant.now().getEpochSecond() >= expiresAt) {
            throw new IllegalArgumentException("Expired bearer token");
        }
        return new ReserveFlowPrincipal(UUID.fromString(parts[0]), parts[0], UserRole.valueOf(parts[1]));
    }

    private String sign(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(
                    mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to sign bearer token", exception);
        }
    }
}
