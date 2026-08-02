package com.codesync.auth.service.implementation;

import com.codesync.auth.entity.PasswordResetToken;
import com.codesync.auth.entity.User;
import com.codesync.auth.exceptionhandler.UserNotFoundException;
import com.codesync.auth.repository.PasswordResetTokenRepository;
import com.codesync.auth.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordResetTokenRepository tokenRepository;

    private PasswordResetService passwordResetService;

    @BeforeEach
    void setUp() {
        passwordResetService = new PasswordResetService(mailSender, userRepository, tokenRepository);
        ReflectionTestUtils.setField(passwordResetService, "frontendUrl", "http://localhost:3001");
        ReflectionTestUtils.setField(passwordResetService, "mailFrom", "noreply@example.com");
    }

    @Test
    void forgotPasswordReplacesExistingTokenAndSendsMail() {
        User user = new User();
        user.setEmail("user@mail.com");
        PasswordResetToken existing = new PasswordResetToken();
        existing.setToken("old-token");

        when(userRepository.findByEmail("user@mail.com")).thenReturn(Optional.of(user));
        when(tokenRepository.findByUser(user)).thenReturn(Optional.of(existing));

        passwordResetService.forgotPassword("user@mail.com");

        verify(tokenRepository).delete(existing);
        verify(tokenRepository).save(any(PasswordResetToken.class));
        ArgumentCaptor<SimpleMailMessage> mailCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(mailCaptor.capture());
        assertThat(mailCaptor.getValue().getFrom()).isEqualTo("noreply@example.com");
    }

    @Test
    void forgotPasswordThrowsWhenEmailNotFound() {
        when(userRepository.findByEmail("missing@mail.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> passwordResetService.forgotPassword("missing@mail.com"))
                .isInstanceOf(UserNotFoundException.class)
                .hasMessageContaining("No account found with that email");
    }

    @Test
    void validateAndFetchThrowsAndDeletesWhenTokenExpired() {
        PasswordResetToken token = new PasswordResetToken();
        token.setToken("expired");
        token.setExpiryDate(LocalDateTime.now().minusMinutes(1));
        when(tokenRepository.findByToken("expired")).thenReturn(Optional.of(token));

        assertThatThrownBy(() -> passwordResetService.validateAndFetch("expired"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Token has expired");
        verify(tokenRepository).delete(token);
    }

    @Test
    void validateAndFetchReturnsTokenWhenValid() {
        PasswordResetToken token = new PasswordResetToken();
        token.setToken("valid");
        token.setExpiryDate(LocalDateTime.now().plusMinutes(10));
        when(tokenRepository.findByToken("valid")).thenReturn(Optional.of(token));

        PasswordResetToken fetched = passwordResetService.validateAndFetch("valid");

        assertThat(fetched).isSameAs(token);
    }

    @Test
    void deleteTokenDelegatesToRepository() {
        PasswordResetToken token = new PasswordResetToken();

        passwordResetService.deleteToken(token);

        verify(tokenRepository).delete(token);
    }
}
