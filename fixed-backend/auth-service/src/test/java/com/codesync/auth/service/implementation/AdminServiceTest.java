package com.codesync.auth.service.implementation;

import com.codesync.auth.dto.AdminLoginDto;
import com.codesync.auth.dto.DeveloperApplicationDto;
import com.codesync.auth.entity.Admin;
import com.codesync.auth.entity.DeveloperApplicationReceived;
import com.codesync.auth.repository.AdminRepository;
import com.codesync.auth.repository.DeveloperApplication;
import com.codesync.auth.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminServiceTest {

    @Mock
    private AdminRepository adminRepository;

    @Mock
    private DeveloperApplication developerApplicationRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private JwtService jwtService;

    @InjectMocks
    private AdminService adminService;

    @Test
    void loginAdminReturnsTokenWhenCredentialsMatch() {
        Admin admin = admin("keshav", "Keshav@123");
        AdminLoginDto dto = login("keshav", "Keshav@123");
        when(userRepository.findByUserName("keshav")).thenReturn(Optional.empty());
        when(adminRepository.findByUsername("keshav")).thenReturn(Optional.of(admin));
        when(jwtService.generateAdminToken(admin)).thenReturn("jwt-token");

        java.util.Map<String, String> response = adminService.loginAdmin(dto);

        assertThat(response.get("token")).isEqualTo("jwt-token");
        assertThat(response.get("role")).isEqualTo("ADMIN");
        verify(jwtService).generateAdminToken(admin);
    }

    @Test
    void loginAdminThrowsBadCredentialsWhenPasswordDoesNotMatch() {
        Admin admin = admin("keshav", "Keshav@123");
        when(userRepository.findByUserName("keshav")).thenReturn(Optional.empty());
        when(adminRepository.findByUsername("keshav")).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> adminService.loginAdmin(login("keshav", "wrong")))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("Invalid admin credentials");
    }

    @Test
    void loginAdminThrowsBadCredentialsWhenAdminMissing() {
        when(userRepository.findByUserName("missing")).thenReturn(Optional.empty());
        when(adminRepository.findByUsername("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> adminService.loginAdmin(login("missing", "secret")))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void getAllPendingApplicationsNormalizesBlankStatusesAndReturnsOnlyPending() {
        DeveloperApplicationReceived pendingFromBlank = new DeveloperApplicationReceived();
        pendingFromBlank.setId(1);
        pendingFromBlank.setName("Dev One");
        pendingFromBlank.setEmail("dev1@mail.com");
        pendingFromBlank.setCompanyName("CodeSync");
        pendingFromBlank.setStatus("");

        DeveloperApplicationReceived alreadyApproved = new DeveloperApplicationReceived();
        alreadyApproved.setId(2);
        alreadyApproved.setName("Dev Two");
        alreadyApproved.setEmail("dev2@mail.com");
        alreadyApproved.setCompanyName("CodeSync");
        alreadyApproved.setStatus("APPROVED");

        when(developerApplicationRepository.findAll()).thenReturn(List.of(pendingFromBlank, alreadyApproved));

        List<DeveloperApplicationDto> result = adminService.getAllPendingApplications();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getEmail()).isEqualTo("dev1@mail.com");
        verify(developerApplicationRepository).saveAll(anyList());
    }

    private static Admin admin(String username, String rawPassword) {
        Admin admin = new Admin();
        admin.setAdminId(1);
        admin.setUsername(username);
        admin.setPasswordHash(new BCryptPasswordEncoder(12).encode(rawPassword));
        admin.setRole("ADMIN");
        return admin;
    }

    private static AdminLoginDto login(String username, String password) {
        AdminLoginDto dto = new AdminLoginDto();
        dto.setUsername(username);
        dto.setPassword(password);
        return dto;
    }
}
