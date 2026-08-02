package com.codesync.auth.component;

import com.codesync.auth.entity.Admin;
import com.codesync.auth.repository.AdminRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Optional admin bootstrap runner for local setup.
 * Enable explicitly with app.admin.bootstrap.enabled=true.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AdminDataInitializer implements CommandLineRunner {

    private final AdminRepository adminRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.bootstrap.enabled:false}")
    private boolean bootstrapEnabled;

    @Value("${app.admin.username:}")
    private String bootstrapUsername;

    @Value("${app.admin.password:}")
    private String bootstrapPassword;

    @Override
    public void run(String... args) {
        if (!bootstrapEnabled) {
            return;
        }

        if (bootstrapUsername == null || bootstrapUsername.isBlank()
                || bootstrapPassword == null || bootstrapPassword.isBlank()) {
            log.warn("Admin bootstrap enabled but credentials are missing. Skipping bootstrap.");
            return;
        }

        adminRepository.findByUsername(bootstrapUsername).ifPresentOrElse(admin -> {
            if (!passwordEncoder.matches(bootstrapPassword, admin.getPasswordHash())) {
                admin.setPasswordHash(passwordEncoder.encode(bootstrapPassword));
                admin.setRole("ADMIN");
                adminRepository.save(admin);
                log.info("Bootstrap admin password updated for '{}'", bootstrapUsername);
            }
        }, () -> {
            Admin admin = new Admin();
            admin.setUsername(bootstrapUsername);
            admin.setPasswordHash(passwordEncoder.encode(bootstrapPassword));
            admin.setRole("ADMIN");
            adminRepository.save(admin);
            log.info("Bootstrap admin '{}' created", bootstrapUsername);
        });
    }
}
