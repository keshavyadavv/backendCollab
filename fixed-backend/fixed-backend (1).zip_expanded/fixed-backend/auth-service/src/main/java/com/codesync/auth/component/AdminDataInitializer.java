package com.codesync.auth.component;

import com.codesync.auth.entity.Admin;
import com.codesync.auth.repository.AdminRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Ensures the hardcoded admin account (keshav / Keshav@123) is present and
 * reset to the expected dev credentials on startup.
 */
@Component
@RequiredArgsConstructor
public class AdminDataInitializer implements CommandLineRunner {

    private final AdminRepository adminRepository;

    @Override
    public void run(String... args) {
        Admin admin = adminRepository.findByUsernameIgnoreCase("keshav")
                .orElseGet(() -> adminRepository.findByUsernameIgnoreCase("admin")
                        .orElseGet(() -> adminRepository.findByUsernameIgnoreCase("Ashish").orElseGet(Admin::new)));
        admin.setUsername("keshav");
        admin.setPasswordHash(new BCryptPasswordEncoder(12).encode("Keshav@123"));
        admin.setRole("ADMIN");
        adminRepository.save(admin);
        System.out.println("[AdminDataInitializer] Admin 'keshav' credentials ensured.");
    }
}
