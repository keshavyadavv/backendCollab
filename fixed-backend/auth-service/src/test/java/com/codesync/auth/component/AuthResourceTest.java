package com.codesync.auth.component;

import com.codesync.auth.dto.ChangePasswordDto;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthResourceTest {

    @Mock
    private AuthService authService;

    @Mock
    private PasswordResetService passwordResetService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AnalyticsService analyticsService;

    @Mock
    private PasswordEncoder passwordEncoder;

    private AuthResource authResource;

    @BeforeEach
    void setUp() {
        authResource = new AuthResource(
                authService,
                analyticsService,
                passwordResetService,
                userRepository,
                passwordEncoder);
    }

    @Test
    void registerDeveloperEndpointReturnsRemovedFlowMessage() {
        ResponseEntity<String> response = authResource.registerDeveloperApplicationFlowRemoved();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("flow has been removed");
    }

    @Test
    void registerApprovedDeveloperOverridesEmailAndDelegates() {
        RegisterUserDto dto = new RegisterUserDto();
        dto.setEmail("old@mail.com");

        RegisterResponseDto registerResponseDto = new RegisterResponseDto();
        registerResponseDto.setEmail("new@mail.com");
        when(authService.registerDeveloper(dto)).thenReturn(registerResponseDto);

        ResponseEntity<RegisterResponseDto> response = authResource.registerApprovedDeveloper("new@mail.com", dto);

        assertThat(dto.getEmail()).isEqualTo("new@mail.com");
        assertThat(response.getBody().getEmail()).isEqualTo("new@mail.com");
    }

    @Test
    void registerAndLoginDelegateToAuthService() {
        RegisterUserDto registerUserDto = new RegisterUserDto();
        RegisterResponseDto registerResponseDto = new RegisterResponseDto();
        registerResponseDto.setUserName("keshav");
        when(authService.registerUser(registerUserDto)).thenReturn(registerResponseDto);

        LoginUserDto loginUserDto = new LoginUserDto();
        loginUserDto.setUserName("keshav");
        loginUserDto.setPassword("Keshav@123");
        when(authService.login("keshav", "Keshav@123")).thenReturn("jwt");

        assertThat(authResource.register(registerUserDto).getBody().getUserName()).isEqualTo("keshav");
        assertThat(authResource.login(loginUserDto).getBody()).isEqualTo("jwt");
    }

    @Test
    void getUserLookupEndpointsHandleMissingAndPresentUsers() {
        when(authService.getUserIdByUsername("missing")).thenReturn(null);
        when(authService.getUserIdByUsername("keshav")).thenReturn(7);
        when(authService.getUserIdByEmail("keshav@mail.com")).thenReturn(9);

        ResponseEntity<Long> missing = authResource.getUserIdByUsername("missing");
        ResponseEntity<Long> present = authResource.getUserIdByUsername("keshav");
        ResponseEntity<Long> byEmail = authResource.getUserIdByEmail("keshav@mail.com");

        assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(present.getBody()).isEqualTo(7L);
        assertThat(byEmail.getBody()).isEqualTo(9L);
    }

    @Test
    void searchAndRefreshEndpointsDelegateToAuthService() {
        UserProfileDto user = new UserProfileDto();
        user.setFullName("Keshav");
        when(authService.searchUsers("ke")).thenReturn(List.of(user));
        when(authService.refreshToken("Bearer token")).thenReturn("new-token");

        ResponseEntity<List<UserProfileDto>> users = authResource.searchUsers("ke");
        ResponseEntity<String> refreshed = authResource.refresh("Bearer token");

        assertThat(users.getBody()).hasSize(1);
        assertThat(refreshed.getBody()).isEqualTo("new-token");
    }

    @Test
    void profileAndPasswordEndpointsDelegateToAuthService() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin", "secret", List.of(() -> "ROLE_ADMIN")));

        UserProfileDto profile = new UserProfileDto();
        profile.setFullName("Profile");
        when(authService.getUserById(10)).thenReturn(profile);
        when(authService.updateProfile(any(), any())).thenReturn(profile);

        ChangePasswordDto changePasswordDto = new ChangePasswordDto();
        UpdateUserProfileDto updateUserProfileDto = new UpdateUserProfileDto();

        assertThat(authResource.getProfile(10).getBody().getFullName()).isEqualTo("Profile");
        assertThat(authResource.updateProfile(10, updateUserProfileDto).getBody().getFullName()).isEqualTo("Profile");
        assertThat(authResource.changePassword(10, changePasswordDto).getBody()).isEqualTo("Password updated successfully");
        verify(authService).changePassword(10, changePasswordDto);
    }

    @Test
    void logoutDelegatesToAuthService() {
        ResponseEntity<String> response = authResource.logout("Bearer token");

        verify(authService).logout("Bearer token");
        assertThat(response.getBody()).isEqualTo("Logged out successfully");
    }

    @Test
    void forgotPasswordAlwaysReturnsGenericResponse() {
        doThrow(new UserNotFoundException("not found")).when(passwordResetService).forgotPassword("missing@mail.com");

        ForgotPasswordRequestDto dto = new ForgotPasswordRequestDto();
        dto.setEmail("missing@mail.com");
        ResponseEntity<ForgotPasswordResponseDto> response = authResource.forgotPassword(dto);

        assertThat(response.getBody().getMessage()).contains("If that email exists");
        assertThat(response.getBody().getResetLink()).isNull();
    }

    @Test
    void resetPasswordValidatesInputAndPersistsEncodedPassword() {
        User user = new User();
        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setUser(user);
        when(passwordResetService.validateAndFetch("token-2")).thenReturn(resetToken);
        when(passwordEncoder.encode("New@1234")).thenReturn("encoded-password");

        ResetPasswordRequestDto dto = new ResetPasswordRequestDto();
        dto.setPassword("New@1234");
        dto.setConfirmPassword("New@1234");

        ResponseEntity<String> ok = authResource.resetPassword("token-2", dto);

        assertThat(ok.getBody()).isEqualTo("Password updated successfully");
        assertThat(user.getPasswordHash()).isEqualTo("encoded-password");
        verify(userRepository).save(user);
        verify(passwordResetService).deleteToken(resetToken);
    }
}
