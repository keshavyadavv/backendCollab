package com.codesync.auth.component;

import com.codesync.auth.entity.User;
import com.codesync.auth.repository.UserRepository;
import com.codesync.auth.service.implementation.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OAuthSuccessHandlerTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private JwtService jwtService;

    @Mock
    private HttpServletRequest request;

    @Mock
    private HttpServletResponse response;

    @Test
    void gitHubHandlerCreatesUserWhenMissingAndRedirectsWithToken() throws IOException {
        GitHubOAuthSuccessHandler handler = new GitHubOAuthSuccessHandler(userRepository, jwtService);
        ReflectionTestUtils.setField(handler, "frontendUrl", "http://localhost:3001");

        OAuth2User oauth2User = new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("ROLE_USER")),
                Map.of(
                        "email", "dev@mail.com",
                        "login", "dev-user",
                        "name", "Dev User",
                        "avatar_url", "avatar.png"),
                "email");

        when(userRepository.findByEmail("dev@mail.com")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(jwtService.generateToken(any(User.class))).thenReturn("jwt-token");

        handler.onAuthenticationSuccess(
                request,
                response,
                new UsernamePasswordAuthenticationToken(oauth2User, null, oauth2User.getAuthorities()));

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertThat(userCaptor.getValue().getProvider()).isEqualTo("GITHUB");
        verify(response).sendRedirect("http://localhost:3001/oauth/callback?token=jwt-token");
    }

    @Test
    void googleHandlerUsesExistingUserAndRedirectsWithToken() throws IOException {
        GoogleOAuthSuccessHandler handler = new GoogleOAuthSuccessHandler(userRepository, jwtService);
        ReflectionTestUtils.setField(handler, "frontendUrl", "http://localhost:3001");

        OAuth2User oauth2User = new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("ROLE_USER")),
                Map.of(
                        "email", "existing@mail.com",
                        "name", "Existing User",
                        "picture", "pic.png"),
                "email");

        User existing = new User();
        existing.setEmail("existing@mail.com");
        existing.setUserName("existing");
        existing.setRole("DEVELOPER");
        when(userRepository.findByEmail("existing@mail.com")).thenReturn(Optional.of(existing));
        when(jwtService.generateToken(existing)).thenReturn("existing-token");

        handler.onAuthenticationSuccess(
                request,
                response,
                new UsernamePasswordAuthenticationToken(oauth2User, null, oauth2User.getAuthorities()));

        verify(userRepository, never()).save(any(User.class));
        verify(response).sendRedirect("http://localhost:3001/oauth/callback?token=existing-token");
    }
}
