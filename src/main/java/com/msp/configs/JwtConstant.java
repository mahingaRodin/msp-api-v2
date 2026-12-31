package com.msp.configs;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

public final class JwtConstant {
    private JwtConstant() {}
    public static final String JWT_HEADER = "Authorization";
    private static final String LOCAL_KEY = UUID.randomUUID().toString() + UUID.randomUUID();

    // MSP issues compact signed JWTs only. Reject JWE before invoking any parser.
    static io.jsonwebtoken.Claims parseSignedClaims(String token, javax.crypto.SecretKey key) {
        if (token == null || token.length() > 8192 ||
                token.chars().filter(c -> c == '.').count() != 2) {
            throw new io.jsonwebtoken.MalformedJwtException("Expected a compact signed JWT");
        }
        return io.jsonwebtoken.Jwts.parser().verifyWith(key).zip().clear().and().build()
                .parseSignedClaims(token).getPayload();
    }

    static String signingSecret(Environment env) {
        String secret = env.getProperty("JWT_SECRET");
        if (secret != null && !secret.isBlank() && secret.getBytes(StandardCharsets.UTF_8).length >= 32)
            return secret;
        if (env.acceptsProfiles(Profiles.of("prod", "demo", "k8s")))
            throw new IllegalStateException("JWT_SECRET requires at least 32 bytes");
        return LOCAL_KEY;
    }
}
