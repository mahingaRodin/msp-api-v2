package com.msp.configs;

import com.msp.enums.EUserRole;
import com.msp.enums.EUserStatus;
import com.msp.models.User;
import com.msp.repositories.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/** Optional, creation-only platform administrator bootstrap. */
@Component
@Order(1)
@RequiredArgsConstructor
@Slf4j
@org.springframework.context.annotation.Profile("!demo")
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.email:}")
    private String adminEmail;

    @Value("${app.admin.password:}")
    private String adminPassword;

    @Override
    @Transactional
    public void run(String... args) {
        log.info("=== Starting Data Initialization ===");

        if (adminEmail == null || adminEmail.isBlank() || adminPassword == null || adminPassword.isBlank()) return;
        try {
            ensureSuperAdmin();
            log.info("=== Data Initialization Complete! ===");
        } catch (Exception e) {
            log.error("Error during data initialization — continuing without blocking startup", e);
        }
    }

    private void ensureSuperAdmin() {
        List<User> matches = userRepository.findAllByEmail(adminEmail);
        if (!matches.isEmpty()) return;
        User adminUser = User.builder()
                .email(adminEmail)
                .password(passwordEncoder.encode(adminPassword))
                .firstName("Mahinga")
                .lastName("Rodin")
                .role(EUserRole.ROLE_SUPER_ADMIN)
                .userStatus(EUserStatus.ACTIVE)
                .emailVerified(true)
                .phone("+250794415318")
                .tenantId(null)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .lastLogin(LocalDateTime.now())
                .build();
        userRepository.save(adminUser);
        log.info("Super admin created");
    }
}
