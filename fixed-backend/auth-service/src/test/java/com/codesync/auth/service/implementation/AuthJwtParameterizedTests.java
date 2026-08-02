package com.codesync.auth.service.implementation;

import com.codesync.auth.dto.ChangePasswordDto;
import com.codesync.auth.dto.RegisterResponseDto;
import com.codesync.auth.dto.RegisterUserDto;
import com.codesync.auth.dto.UpdateUserProfileDto;
import com.codesync.auth.dto.UserProfileDto;
import com.codesync.auth.entity.Admin;
import com.codesync.auth.entity.User;
import com.codesync.auth.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthJwtParameterizedTests {

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuthenticationManager authenticationManager;

    @InjectMocks
    private AuthServiceImpl authService;

    private final JwtService jwtService = new JwtService();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(jwtService, "secretKey", "01234567890123456789012345678901");
        ReflectionTestUtils.setField(authService, "jwtService", jwtService);
        ReflectionTestUtils.setField(authService, "modelMapper", new ModelMapper());
    }

    @ParameterizedTest(name = "user token roundtrip {index}")
    @MethodSource("userCases")
    void jwtServiceRoundTripsUserTokens(int index) {
        User user = new User();
        user.setUserId(index);
        user.setUserName("auth-user-" + index);
        user.setEmail("auth" + index + "@mail.com");
        user.setRole(index % 2 == 0 ? "USER" : "DEVELOPER");
        user.setProvider("LOCAL");

        String token = jwtService.generateToken(user);

        assertThat(jwtService.extractUsername(token)).isEqualTo("auth-user-" + index);
        assertThat(jwtService.extractRole(token)).isEqualTo(user.getRole());
        assertThat(jwtService.isTokenValid(token, "auth-user-" + index)).isTrue();
    }

    @ParameterizedTest(name = "admin token roundtrip {index}")
    @MethodSource("adminCases")
    void jwtServiceRoundTripsAdminTokens(int index) {
        Admin admin = new Admin();
        admin.setAdminId(index);
        admin.setUsername("admin-" + index);

        String token = jwtService.generateAdminToken(admin);

        assertThat(jwtService.extractUsername(token)).isEqualTo("admin-" + index);
        assertThat(jwtService.extractRole(token)).isEqualTo("ADMIN");
    }

    @Test
    void registerCreatesDeveloperUser() {
        RegisterUserDto dto = new RegisterUserDto();
        dto.setUserName("user1");
        dto.setEmail("user1@mail.com");
        dto.setFullName("User One");
        dto.setPassword("Secret@123");

        when(userRepository.existsByEmail(dto.getEmail())).thenReturn(false);
        when(userRepository.existsByUserName(dto.getUserName())).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User saved = inv.getArgument(0);
            saved.setUserId(101);
            return saved;
        });

        RegisterResponseDto response = authService.registerUser(dto);

        assertThat(response.getUserId()).isEqualTo(101);
        assertThat(response.getRole()).isEqualTo("DEVELOPER");
    }

    @Test
    void loginReturnsGeneratedTokenWhenAuthenticationSucceeds() {
        Authentication authentication = new UsernamePasswordAuthenticationToken("keshav", null, java.util.List.of());
        User user = new User();
        user.setUserId(1);
        user.setUserName("keshav");
        user.setEmail("keshav@mail.com");
        user.setRole("DEVELOPER");
        user.setIsActive(true);
        user.setProvider("LOCAL");

        when(authenticationManager.authenticate(any())).thenReturn(authentication);
        when(userRepository.findByUserName("keshav")).thenReturn(Optional.of(user));

        String token = authService.login("keshav", "Keshav@123");

        assertThat(jwtService.extractUsername(token)).isEqualTo("keshav");
    }

    @Test
    void getUserIdByUsernameReturnsNullWhenUserMissing() {
        when(userRepository.findByUserName("missing")).thenReturn(Optional.empty());

        assertThat(authService.getUserIdByUsername("missing")).isNull();
    }

    @Test
    void getUserByIdMapsUserToDto() {
        User user = new User();
        user.setUserId(7);
        user.setFullName("Mapped User");
        when(userRepository.findByUserId(7)).thenReturn(Optional.of(user));

        UserProfileDto profile = authService.getUserById(7);

        assertThat(profile.getFullName()).isEqualTo("Mapped User");
    }

    @Test
    void updateProfileChangesOnlyProvidedFields() {
        User user = new User();
        user.setUserId(8);
        user.setFullName("Old");
        user.setAvatarUrl("old.png");
        user.setBio("old bio");
        UpdateUserProfileDto dto = new UpdateUserProfileDto();
        dto.setFullName("New");
        dto.setBio("new bio");
        when(userRepository.findById(8)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);

        UserProfileDto result = authService.updateProfile(8, dto);

        assertThat(result.getFullName()).isEqualTo("New");
        assertThat(result.getBio()).isEqualTo("new bio");
        assertThat(user.getAvatarUrl()).isEqualTo("old.png");
    }

    @Test
    void changePasswordThrowsWhenOldPasswordDoesNotMatch() {
        User user = new User();
        user.setUserId(9);
        user.setPasswordHash(new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder(12).encode("right"));
        ChangePasswordDto dto = new ChangePasswordDto();
        dto.setOldPassword("wrong");
        dto.setNewPassword("New@123");
        when(userRepository.findById(9)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.changePassword(9, dto))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Old password is incorrect");
    }

    @Test
    void refreshTokenReturnsNewTokenForValidBearerToken() {
        User user = new User();
        user.setUserId(1);
        user.setUserName("refresh-user");
        user.setEmail("refresh@mail.com");
        user.setRole("USER");
        user.setProvider("LOCAL");
        String token = jwtService.generateToken(user);
        when(userRepository.findByUserName("refresh-user")).thenReturn(Optional.of(user));

        String refreshed = authService.refreshToken("Bearer " + token);

        assertThat(jwtService.extractUsername(refreshed)).isEqualTo("refresh-user");
    }

    static Stream<Integer> userCases() {
        return IntStream.rangeClosed(1, 24).boxed();
    }

    static Stream<Integer> adminCases() {
        return IntStream.rangeClosed(1, 12).boxed();
    }
}
