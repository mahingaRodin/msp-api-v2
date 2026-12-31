package com.msp.configs;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;

class JwtConstantTest {
    @ParameterizedTest
    @ValueSource(strings = {"demo", "prod", "k8s"})
    void hostedProfilesRequireAStrongSigningKey(String profile) {
        var env = new MockEnvironment();
        env.setActiveProfiles(profile);
        assertThrows(IllegalStateException.class, () -> new JwtProvider(env));
        env.setProperty("JWT_SECRET", "short");
        assertThrows(IllegalStateException.class, () -> new JwtProvider(env));
        env.setProperty("JWT_SECRET", java.util.UUID.randomUUID().toString());
        assertDoesNotThrow(() -> new JwtProvider(env));
    }

    @org.junit.jupiter.api.Test
    void acceptsOnlyUncompressedSignedTokens() {
        var key = io.jsonwebtoken.Jwts.SIG.HS256.key().build();
        String signed = io.jsonwebtoken.Jwts.builder().subject("test").signWith(key).compact();
        assertEquals("test", JwtConstant.parseSignedClaims(signed, key).getSubject());
        assertThrows(io.jsonwebtoken.MalformedJwtException.class,
                () -> JwtConstant.parseSignedClaims("a.b.c.d.e", key));
        String zipped = io.jsonwebtoken.Jwts.builder().subject("test")
                .compressWith(io.jsonwebtoken.Jwts.ZIP.GZIP).signWith(key).compact();
        assertThrows(io.jsonwebtoken.JwtException.class, () -> JwtConstant.parseSignedClaims(zipped, key));
    }
}
