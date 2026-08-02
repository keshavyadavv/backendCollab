package com.codesync.auth.component;

import com.codesync.auth.entity.Admin;
import com.codesync.auth.repository.AdminRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminDataInitializerTest {

    @Mock
    private AdminRepository adminRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private AdminDataInitializer initializer;

    @BeforeEach
    void setUp() {
        initializer = new AdminDataInitializer(adminRepository, passwordEncoder);
    }

    @Test
    void runDoesNothingWhenBootstrapDisabled() {
        ReflectionTestUtils.setField(initializer, "bootstrapEnabled", false);

        initializer.run();

        verifyNoInteractions(adminRepository);
    }

    @Test
    void runDoesNothingWhenBootstrapCredentialsMissing() {
        ReflectionTestUtils.setField(initializer, "bootstrapEnabled", true);
        ReflectionTestUtils.setField(initializer, "bootstrapUsername", "");
        ReflectionTestUtils.setField(initializer, "bootstrapPassword", "");

        initializer.run();

        verifyNoInteractions(adminRepository);
    }

    @Test
    void runCreatesAdminWhenMissing() {
        ReflectionTestUtils.setField(initializer, "bootstrapEnabled", true);
        ReflectionTestUtils.setField(initializer, "bootstrapUsername", "admin");
        ReflectionTestUtils.setField(initializer, "bootstrapPassword", "Secret@123");
        when(adminRepository.findByUsername("admin")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("Secret@123")).thenReturn("encoded");

        initializer.run();

        ArgumentCaptor<Admin> captor = ArgumentCaptor.forClass(Admin.class);
        verify(adminRepository).save(captor.capture());
        assertThat(captor.getValue().getUsername()).isEqualTo("admin");
        assertThat(captor.getValue().getPasswordHash()).isEqualTo("encoded");
        assertThat(captor.getValue().getRole()).isEqualTo("ADMIN");
    }

    @Test
    void runUpdatesAdminPasswordWhenDoesNotMatch() {
        ReflectionTestUtils.setField(initializer, "bootstrapEnabled", true);
        ReflectionTestUtils.setField(initializer, "bootstrapUsername", "admin");
        ReflectionTestUtils.setField(initializer, "bootstrapPassword", "Secret@123");

        Admin admin = new Admin();
        admin.setUsername("admin");
        admin.setPasswordHash("old-hash");

        when(adminRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(passwordEncoder.matches("Secret@123", "old-hash")).thenReturn(false);
        when(passwordEncoder.encode("Secret@123")).thenReturn("new-hash");

        initializer.run();

        assertThat(admin.getPasswordHash()).isEqualTo("new-hash");
        assertThat(admin.getRole()).isEqualTo("ADMIN");
        verify(adminRepository).save(admin);
    }

    @Test
    void runSkipsUpdateWhenPasswordAlreadyMatches() {
        ReflectionTestUtils.setField(initializer, "bootstrapEnabled", true);
        ReflectionTestUtils.setField(initializer, "bootstrapUsername", "admin");
        ReflectionTestUtils.setField(initializer, "bootstrapPassword", "Secret@123");

        Admin admin = new Admin();
        admin.setUsername("admin");
        admin.setPasswordHash("existing-hash");

        when(adminRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(passwordEncoder.matches("Secret@123", "existing-hash")).thenReturn(true);

        initializer.run();

        verify(adminRepository, never()).save(admin);
    }
}
