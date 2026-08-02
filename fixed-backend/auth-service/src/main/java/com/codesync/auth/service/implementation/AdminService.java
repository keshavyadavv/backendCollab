package com.codesync.auth.service.implementation;

import com.codesync.auth.dto.AdminLoginDto;
import com.codesync.auth.dto.AdminUserSummaryDto;
import com.codesync.auth.dto.DeveloperApplicationDto;
import com.codesync.auth.dto.RoleUpdateResponseDto;
import com.codesync.auth.entity.Admin;
import com.codesync.auth.entity.DeveloperApplicationReceived;
import com.codesync.auth.entity.User;
import com.codesync.auth.repository.AdminRepository;
import com.codesync.auth.repository.DeveloperApplication;
import com.codesync.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminService {

    private static final String ROLE_USER = "USER";
    private static final String ROLE_DEVELOPER = "DEVELOPER";
    private static final String ROLE_ADMIN = "ADMIN";
    private static final String ROLE_SUPER_ADMIN = "SUPER_ADMIN";

    private final AdminRepository adminRepository;
    private final DeveloperApplication developerApplicationRepository;
    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(12);

    @Value("${app.super-admin.username:keshav}")
    private String superAdminUsername;

    /**
     * Validates admin credentials and returns a JWT with role=ADMIN.
     */
    public java.util.Map<String, String> loginAdmin(AdminLoginDto dto) {
        User platformUser = userRepository.findByUserName(dto.getUsername()).orElse(null);
        if (platformUser != null) {
            String resolvedRole = resolveUserRole(platformUser);
            if ((ROLE_ADMIN.equalsIgnoreCase(resolvedRole) || ROLE_SUPER_ADMIN.equalsIgnoreCase(resolvedRole))
                    && passwordEncoder.matches(dto.getPassword(), platformUser.getPasswordHash())) {
                String token = jwtService.generateToken(platformUser);
                return java.util.Map.of("token", token, "role", resolvedRole);
            }
        }

        Admin admin = adminRepository.findByUsername(dto.getUsername())
                .orElseThrow(() -> new BadCredentialsException("Invalid admin credentials"));

        if (!passwordEncoder.matches(dto.getPassword(), admin.getPasswordHash())) {
            throw new BadCredentialsException("Invalid admin credentials");
        }

        admin.setRole(resolveAdminRole(admin));
        String token = jwtService.generateAdminToken(admin);
        return java.util.Map.of("token", token, "role", admin.getRole());
    }

    /**
     * Returns all pending developer applications (without the resume blob).
     */
    public List<DeveloperApplicationDto> getAllPendingApplications() {
        List<DeveloperApplicationReceived> allApplications = developerApplicationRepository.findAll();
        List<DeveloperApplicationReceived> normalizedApplications = new ArrayList<>();

        for (DeveloperApplicationReceived application : allApplications) {
            if (application.getStatus() == null || application.getStatus().isBlank()) {
                application.setStatus("PENDING");
                normalizedApplications.add(application);
            }
        }

        if (!normalizedApplications.isEmpty()) {
            developerApplicationRepository.saveAll(normalizedApplications);
        }

        return allApplications.stream()
                .filter(app -> "PENDING".equalsIgnoreCase(app.getStatus()))
                .map(app -> new DeveloperApplicationDto(
                        app.getId(),
                        app.getName(),
                        app.getEmail(),
                        app.getCompanyName(),
                        app.getCreatedAt()))
                .collect(Collectors.toList());
    }

    public List<AdminUserSummaryDto> getAllUsers() {
        return userRepository.findAll()
                .stream()
                .map(this::toSummary)
                .collect(Collectors.toList());
    }

    public List<AdminUserSummaryDto> getActiveDevelopers() {
        return userRepository.findByIsActiveTrueOrderByUserNameAsc()
                .stream()
                .filter(user -> ROLE_DEVELOPER.equalsIgnoreCase(resolveUserRole(user)))
                .map(this::toSummary)
                .collect(Collectors.toList());
    }

    public RoleUpdateResponseDto promoteDeveloperToAdmin(Integer userId) {
        requireSuperAdmin();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        if (!ROLE_DEVELOPER.equalsIgnoreCase(resolveUserRole(user))) {
            throw new IllegalArgumentException("Only developer accounts can be promoted to admin");
        }

        user.setRole(ROLE_ADMIN);
        userRepository.save(user);
        return new RoleUpdateResponseDto(user.getUserId(), user.getUserName(), user.getRole(), user.getIsActive(),
                "Developer promoted to admin successfully");
    }

    public RoleUpdateResponseDto demoteAdminToDeveloper(Integer userId) {
        requireSuperAdmin();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        String currentRole = resolveUserRole(user);
        if (ROLE_SUPER_ADMIN.equalsIgnoreCase(currentRole)) {
            throw new IllegalArgumentException("Super admin cannot be demoted");
        }
        if (!ROLE_ADMIN.equalsIgnoreCase(currentRole)) {
            throw new IllegalArgumentException("Only admin accounts can be demoted to developer");
        }

        user.setRole(ROLE_DEVELOPER);
        userRepository.save(user);
        return new RoleUpdateResponseDto(user.getUserId(), user.getUserName(), user.getRole(), user.getIsActive(),
                "Admin demoted to developer successfully");
    }

    public RoleUpdateResponseDto demoteDeveloperToUser(Integer userId) {
        requireSuperAdmin();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        String currentRole = resolveUserRole(user);
        if (!ROLE_DEVELOPER.equalsIgnoreCase(currentRole)) {
            throw new IllegalArgumentException("Only developer accounts can be demoted to user");
        }

        user.setRole(ROLE_USER);
        userRepository.save(user);
        return new RoleUpdateResponseDto(user.getUserId(), user.getUserName(), user.getRole(), user.getIsActive(),
                "Developer demoted to user successfully");
    }

    public RoleUpdateResponseDto toggleBlockedStatus(Integer userId) {
        requireAdmin();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        String currentRole = resolveUserRole(user);
        if (ROLE_SUPER_ADMIN.equalsIgnoreCase(currentRole)) {
            throw new IllegalArgumentException("Super admin cannot be blocked");
        }
        if (!ROLE_DEVELOPER.equalsIgnoreCase(currentRole)) {
            throw new IllegalArgumentException("Only developer accounts can be blocked or unblocked");
        }

        boolean nextActive = !Boolean.TRUE.equals(user.getIsActive());
        user.setIsActive(nextActive);
        userRepository.save(user);

        String message = nextActive ? "User unblocked successfully" : "User blocked successfully";
        return new RoleUpdateResponseDto(user.getUserId(), user.getUserName(), resolveUserRole(user), user.getIsActive(), message);
    }

    private void requireAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean isAdmin = authentication != null
                && authentication.isAuthenticated()
                && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equalsIgnoreCase(authority.getAuthority())
                        || "ROLE_SUPER_ADMIN".equalsIgnoreCase(authority.getAuthority()));
        if (!isAdmin) {
            throw new AccessDeniedException("Only admins can block or unblock developers");
        }
    }

    private AdminUserSummaryDto toSummary(User user) {
        return new AdminUserSummaryDto(
                user.getUserId(),
                user.getUserName(),
                user.getEmail(),
                user.getFullName(),
                resolveUserRole(user),
                user.getIsActive(),
                user.getProvider(),
                user.getCreateAt());
    }

    private void requireSuperAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean isSuperAdmin = authentication != null
                && authentication.isAuthenticated()
                && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_SUPER_ADMIN".equalsIgnoreCase(authority.getAuthority()));
        if (!isSuperAdmin) {
            throw new AccessDeniedException("Only super admin can manage developer roles and blocking");
        }
    }

    private String resolveUserRole(User user) {
        if (user != null && user.getUserName() != null && user.getUserName().equalsIgnoreCase(superAdminUsername)) {
            return ROLE_SUPER_ADMIN;
        }
        return user.getRole() == null || user.getRole().isBlank() ? ROLE_USER : user.getRole();
    }

    private String resolveAdminRole(Admin admin) {
        if (admin.getUsername() != null && admin.getUsername().equalsIgnoreCase(superAdminUsername)) {
            return ROLE_SUPER_ADMIN;
        }
        return admin.getRole() == null || admin.getRole().isBlank() ? ROLE_ADMIN : admin.getRole();
    }
}
