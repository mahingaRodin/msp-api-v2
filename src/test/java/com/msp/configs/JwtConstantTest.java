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
}
