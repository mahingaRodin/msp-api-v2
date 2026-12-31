package com.msp.configs;

import com.msp.models.User;
import com.msp.repositories.UserRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import static org.mockito.Mockito.*;

class DataInitializerTest {
    @Test
    void neverElevatesOrReactivatesAnExistingAccount() {
        var users = mock(UserRepository.class);
        var encoder = mock(PasswordEncoder.class);
        var initializer = new DataInitializer(users, encoder);
        initializer.run();
        verifyNoInteractions(users, encoder);
        String email = "owner@example.invalid";
        ReflectionTestUtils.setField(initializer, "adminEmail", email);
        ReflectionTestUtils.setField(initializer, "adminPassword", java.util.UUID.randomUUID().toString());
        var existing = mock(User.class);
        when(users.findAllByEmail(email)).thenReturn(List.of(existing));
        initializer.run();
        verify(users, never()).save(any());
        verifyNoInteractions(existing, encoder);
    }
}
