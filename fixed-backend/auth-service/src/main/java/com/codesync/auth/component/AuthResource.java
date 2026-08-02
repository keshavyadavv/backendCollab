package com.codesync.auth.component;

import java.util.List;
import java.util.Objects;

import com.codesync.auth.dto.ChangePasswordDto;
import com.codesync.auth.dto.DeveloperAnalyticsDto;
import com.codesync.auth.dto.ForgotPasswordRequestDto;
import com.codesync.auth.dto.ForgotPasswordResponseDto;
import com.codesync.auth.dto.LoginUserDto;
import com.codesync.auth.dto.RegisterResponseDto;
import com.codesync.auth.dto.RegisterUserDto;
import com.codesync.auth.dto.ResetPasswordRequestDto;
import com.codesync.auth.dto.UpdateUserProfileDto;
import com.codesync.auth.dto.UserProfileDto;
import com.codesync.auth.entity.PasswordResetToken;
import com.codesync.auth.entity.User;
import com.codesync.auth.exceptionhandler.UserNotFoundException;
import com.codesync.auth.repository.UserRepository;
import com.codesync.auth.service.AuthService;
import com.codesync.auth.service.implementation.AnalyticsService;
import com.codesync.auth.service.implementation.PasswordResetService;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

@RestController
@RequestMapping("/api/auth")
@Slf4j
public class AuthResource {

    private final UserRepository userRepository;
    private final AuthService authService;
    private final AnalyticsService analyticsService;
    private final PasswordResetService passwordResetService;
    private final PasswordEncoder passwordEncoder;

    public AuthResource(
            AuthService authService,
            AnalyticsService analyticsService,
            PasswordResetService passwordResetService,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder) {
        this.authService = authService;
        this.analyticsService = analyticsService;
        this.passwordResetService = passwordResetService;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @PostMapping("/register/dev")
    public ResponseEntity<String> registerDeveloperApplicationFlowRemoved() {
        return ResponseEntity.badRequest().body("Developer application flow has been removed. Use /api/auth/register to create a developer account directly.");
    }

    @PostMapping("/approvedeveloper")
    public ResponseEntity<RegisterResponseDto> registerApprovedDeveloper(
            @RequestParam String email,
            @Valid @RequestBody RegisterUserDto registerUserDto) {
        registerUserDto.setEmail(email);
        return ResponseEntity.ok(authService.registerDeveloper(registerUserDto));
    }

    @PostMapping("/register")
    public ResponseEntity<RegisterResponseDto> register(@Valid @RequestBody RegisterUserDto registerUserDto) {
        return ResponseEntity.ok(authService.registerUser(registerUserDto));
    }

    @PostMapping("/login")
    public ResponseEntity<String> login(@Valid @RequestBody LoginUserDto loginUserDto) {
        return ResponseEntity.ok(authService.login(loginUserDto.getUserName(), loginUserDto.getPassword()));
    }

    @GetMapping("/users/by-username")
    public ResponseEntity<Long> getUserIdByUsername(@RequestParam("username") String username) {
        Integer userId = authService.getUserIdByUsername(username);
        if (userId == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(userId.longValue());
    }

    @GetMapping("/users/by-email")
    public ResponseEntity<Long> getUserIdByEmail(@RequestParam("email") String email) {
        Integer userId = authService.getUserIdByEmail(email);
        if (userId == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(userId.longValue());
    }

    @GetMapping("/users/search")
    public ResponseEntity<List<UserProfileDto>> searchUsers(@RequestParam("username") String username) {
        return ResponseEntity.ok(authService.searchUsers(username));
    }

    @GetMapping("/users/directory")
    public ResponseEntity<List<UserProfileDto>> getDirectory() {
        return ResponseEntity.ok(userRepository.findByIsActiveTrueOrderByUserNameAsc()
                .stream()
                .map(user -> authService.getUserById(user.getUserId()))
                .toList());
    }

    @PostMapping("/logout")
    public ResponseEntity<String> logout(@RequestHeader("Authorization") String token) {
        authService.logout(token);
        return ResponseEntity.ok("Logged out successfully");
    }

    @PostMapping("/refresh")
    public ResponseEntity<String> refresh(@RequestHeader("Authorization") String token) {
        return ResponseEntity.ok(authService.refreshToken(token));
    }

    @GetMapping("/profile/{userId}")
    public ResponseEntity<UserProfileDto> getProfile(@PathVariable Integer userId) {
        return ResponseEntity.ok(authService.getUserById(userId));
    }

    @GetMapping("/me/analytics")
    public ResponseEntity<DeveloperAnalyticsDto> getMyAnalytics() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("User is not authenticated");
        }

        Integer userId = userRepository.findByUserName(authentication.getName())
                .map(User::getUserId)
                .orElseThrow(() -> new AccessDeniedException("Authenticated user not found"));
        return ResponseEntity.ok(analyticsService.getDeveloperAnalytics(userId));
    }

    @PutMapping("/profile/{userId}")
    public ResponseEntity<UserProfileDto> updateProfile(
            @PathVariable Integer userId,
            @RequestBody UpdateUserProfileDto dto) {
        validateSelfOrAdmin(userId);
        return ResponseEntity.ok(authService.updateProfile(userId, dto));
    }

    @PutMapping("/change-password/{userId}")
    public ResponseEntity<String> changePassword(
            @PathVariable Integer userId,
            @Valid @RequestBody ChangePasswordDto dto) {
        validateSelfOrAdmin(userId);
        authService.changePassword(userId, dto);
        return ResponseEntity.ok("Password updated successfully");
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ForgotPasswordResponseDto> forgotPassword(@Valid @RequestBody ForgotPasswordRequestDto body) {
        try {
            ForgotPasswordResponseDto response = passwordResetService.forgotPassword(body.getEmail());
            return ResponseEntity.ok(response);
        } catch (UserNotFoundException ex) {
            log.debug("Forgot password request handled without exposing user existence");
        }
        return ResponseEntity.ok(new ForgotPasswordResponseDto("If that email exists, a reset link has been sent", null));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<String> resetPassword(
            @RequestParam String token,
            @Valid @RequestBody ResetPasswordRequestDto body) {

        PasswordResetToken resetToken = passwordResetService.validateAndFetch(token);
        User user = resetToken.getUser();
        user.setPasswordHash(passwordEncoder.encode(body.getPassword()));
        userRepository.save(user);
        passwordResetService.deleteToken(resetToken);
        return ResponseEntity.ok("Password updated successfully");
    }

    private void validateSelfOrAdmin(Integer userId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("User is not authenticated");
        }
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equalsIgnoreCase(authority.getAuthority())
                        || "ROLE_SUPER_ADMIN".equalsIgnoreCase(authority.getAuthority()));
        if (admin) {
            return;
        }
        Integer authenticatedUserId = userRepository.findByUserName(authentication.getName())
                .map(User::getUserId)
                .orElse(null);
        if (!Objects.equals(authenticatedUserId, userId)) {
            throw new AccessDeniedException("You can only update your own profile");
        }
    }
}
