package com.codesync.auth.service.implementation;

import com.codesync.auth.dto.ChangePasswordDto;
import com.codesync.auth.dto.RegisterResponseDto;
import com.codesync.auth.dto.RegisterUserDto;
import com.codesync.auth.dto.UpdateUserProfileDto;
import com.codesync.auth.dto.UserProfileDto;
import com.codesync.auth.entity.User;
import com.codesync.auth.exceptionhandler.EmailAlreadyExistsException;
import com.codesync.auth.exceptionhandler.UserNotFoundException;
import com.codesync.auth.exceptionhandler.UsernameAlreadyExistsException;
import com.codesync.auth.repository.AdminRepository;
import com.codesync.auth.repository.UserRepository;
import com.codesync.auth.service.AuthService;
import lombok.extern.slf4j.Slf4j;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Slf4j
public class AuthServiceImpl implements AuthService {

    private static final String ROLE_USER = "USER";
    private static final String ROLE_DEVELOPER = "DEVELOPER";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminRepository adminRepository;

    @Autowired
    private AuthenticationManager authenticationManager;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private ModelMapper modelMapper;

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(12);

    @Override
    public RegisterResponseDto registerUser(RegisterUserDto registerUserDto) {
        return register(registerUserDto, ROLE_DEVELOPER);
    }

    @Override
    public RegisterResponseDto registerDeveloper(RegisterUserDto registerUserDto) {
        return register(registerUserDto, ROLE_DEVELOPER);
    }

    private RegisterResponseDto register(RegisterUserDto registerUserDto, String role) {
        if (userRepository.existsByEmail(registerUserDto.getEmail())) {
            throw new EmailAlreadyExistsException("Email already exists");
        }

        if (userRepository.existsByUserName(registerUserDto.getUserName())) {
            throw new UsernameAlreadyExistsException("Username already exists");
        }

        User user = new User();
        user.setUserName(registerUserDto.getUserName());
        user.setEmail(registerUserDto.getEmail());
        user.setFullName(registerUserDto.getFullName());
        user.setPasswordHash(encoder.encode(registerUserDto.getPassword()));
        user.setRole(role);
        user.setProvider("LOCAL");
        user.setIsActive(true);
        user.setCreateAt(LocalDateTime.now());

        User savedUser = userRepository.save(user);

        RegisterResponseDto response = new RegisterResponseDto();
        response.setUserId(savedUser.getUserId());
        response.setUserName(savedUser.getUserName());
        response.setEmail(savedUser.getEmail());
        response.setRole(savedUser.getRole());
        return response;
    }

    @Override
    public String login(String userName, String password) {
        // If an admin account matches these credentials, always return admin token.
        var adminToken = adminRepository.findByUsernameIgnoreCase(userName)
                .filter(admin -> encoder.matches(password, admin.getPasswordHash()))
                .map(jwtService::generateAdminToken);
        if (adminToken.isPresent()) {
            return adminToken.get();
        }

        Authentication authentication = authenticationManager
                .authenticate(new UsernamePasswordAuthenticationToken(userName, password));

        if (authentication.isAuthenticated()) {
            log.debug("Authentication successful for user '{}'", userName);
            User user = userRepository.findByUserName(userName)
                    .orElseThrow(() -> new UserNotFoundException("User not found exception"));
            if (!Boolean.TRUE.equals(user.getIsActive())) {
                throw new RuntimeException("Your account is inactive.");
            }
            user = ensureDeveloperWorkspaceRole(user);
            return jwtService.generateToken(user);
        }

        return "Login Failed";
    }

    @Override
    public Integer getUserIdByUsername(String username) {
        return userRepository.findByUserName(username)
                .map(User::getUserId)
                .orElse(null);
    }

    @Override
    public Integer getUserIdByEmail(String email) {
        return userRepository.findByEmail(email)
                .map(User::getUserId)
                .orElse(null);
    }

    @Override
    public void logout(String token) {
        // No-op until token blacklisting is implemented.
    }

    @Override
    public String refreshToken(String token) {
        if (token == null || !token.startsWith("Bearer ")) {
            throw new RuntimeException("Authorization header must start with Bearer");
        }

        String rawToken = token.substring(7).trim();
        if (rawToken.isBlank()) {
            throw new RuntimeException("Token cannot be empty");
        }

        String userName = jwtService.extractUserName(rawToken);
        User user = userRepository.findByUserName(userName)
                .orElseThrow(() -> new UserNotFoundException("User not found refresh token "));

        if (!jwtService.isTokenValid(rawToken, userName)) {
            throw new RuntimeException("Invalid or expired token");
        }

        return jwtService.generateToken(user);
    }

    @Override
    public UserProfileDto getUserById(Integer userId) {
        User user = userRepository.findByUserId(userId)
                .orElseThrow(() -> new UserNotFoundException("User not found of this email"));
        return modelMapper.map(user, UserProfileDto.class);
    }

    @Override
    public UserProfileDto updateProfile(Integer userId, UpdateUserProfileDto dto) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("User not found of this userID"));

        if (dto.getFullName() != null) {
            user.setFullName(dto.getFullName());
        }
        if (dto.getAvatarUrl() != null) {
            user.setAvatarUrl(dto.getAvatarUrl());
        }
        if (dto.getBio() != null) {
            user.setBio(dto.getBio());
        }

        userRepository.save(user);
        return modelMapper.map(user, UserProfileDto.class);
    }

    @Override
    public void changePassword(Integer userId, ChangePasswordDto dto) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        if (!encoder.matches(dto.getOldPassword(), user.getPasswordHash())) {
            throw new RuntimeException("Old password is incorrect");
        }

        user.setPasswordHash(encoder.encode(dto.getNewPassword()));
        userRepository.save(user);
    }

    @Override
    public List<UserProfileDto> searchUsers(String username) {
        if (username == null || username.isBlank()) {
            return List.of();
        }

        return userRepository.findByUserNameContainingIgnoreCase(username.trim())
                .stream()
                .map(user -> modelMapper.map(user, UserProfileDto.class))
                .collect(Collectors.toList());
    }

    private User ensureDeveloperWorkspaceRole(User user) {
        String currentRole = user.getRole();
        if (ROLE_USER.equalsIgnoreCase(currentRole) || currentRole == null || currentRole.isBlank()) {
            user.setRole(ROLE_DEVELOPER);
            return userRepository.save(user);
        }
        return user;
    }
}
