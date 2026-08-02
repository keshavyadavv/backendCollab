package com.codesync.auth.component;

import com.codesync.auth.entity.User;
import com.codesync.auth.repository.UserRepository;
import com.codesync.auth.service.implementation.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.LocalDateTime;

@Component
public class GitHubOAuthSuccessHandler implements AuthenticationSuccessHandler {
    private static final String ROLE_DEVELOPER = "DEVELOPER";

    private final UserRepository userRepository;
    private final JwtService jwtService;

    @Value("${app.frontend-url:http://localhost:3000}")
    private String frontendUrl;

    public GitHubOAuthSuccessHandler(UserRepository userRepository, JwtService jwtService) {
        this.userRepository = userRepository;
        this.jwtService = jwtService;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse response,
                                        Authentication authentication) throws IOException {

        OAuth2User oauthUser = (OAuth2User) authentication.getPrincipal();

        String email = oauthUser.getAttribute("email");
        String login = oauthUser.getAttribute("login");
        String name = oauthUser.getAttribute("name");
        String avatar = oauthUser.getAttribute("avatar_url");

        if (email == null) {
            email = login + "@github.com";
        }

        final String finalEmail = email;
        final String finalLogin = login;

        User user = userRepository.findByEmail(finalEmail).orElseGet(() -> {
            User newUser = new User();
            newUser.setEmail(finalEmail);
            newUser.setUserName(finalLogin);
            newUser.setFullName(name);
            newUser.setAvatarUrl(avatar);
            newUser.setProvider("GITHUB");
            newUser.setRole(ROLE_DEVELOPER);
            newUser.setIsActive(true);
            newUser.setCreateAt(LocalDateTime.now());
            return userRepository.save(newUser);
        });

        if (user.getRole() == null || user.getRole().isBlank() || "USER".equalsIgnoreCase(user.getRole())) {
            user.setRole(ROLE_DEVELOPER);
            user = userRepository.save(user);
        }

        String jwt = jwtService.generateToken(user);
        response.sendRedirect(frontendUrl + "/oauth/callback?token=" + jwt);
    }
}
