package com.codesync.auth.service.implementation;

import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import com.codesync.auth.dto.ForgotPasswordResponseDto;
import com.codesync.auth.entity.PasswordResetToken;
import com.codesync.auth.entity.User;
import com.codesync.auth.exceptionhandler.UserNotFoundException;
import com.codesync.auth.repository.PasswordResetTokenRepository;
import com.codesync.auth.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class PasswordResetService {

    private final JavaMailSender mailSender;
    private final UserRepository userRepository;
    private final PasswordResetTokenRepository tokenRepository;

    @Value("${app.frontend-url:http://localhost:3000}")
    private String frontendUrl;

    @Value("${spring.mail.username:}")
    private String mailFrom;

    @Value("${app.password-reset.expose-link-on-mail-failure:false}")
    private boolean exposeLinkOnMailFailure;

    public ForgotPasswordResponseDto forgotPassword(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UserNotFoundException("No account found with that email"));

        // Delete any existing token for this user before creating a new one
        tokenRepository.findByUser(user).ifPresent(tokenRepository::delete);

        String rawToken = UUID.randomUUID().toString();

        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setToken(rawToken);
        resetToken.setUser(user);
        resetToken.setExpiryDate(LocalDateTime.now().plusMinutes(15));
        tokenRepository.save(resetToken);

        return sendResetEmail(user.getEmail(), rawToken);
    }

    public PasswordResetToken validateAndFetch(String token) {
        PasswordResetToken resetToken = tokenRepository.findByToken(token)
                .orElseThrow(() -> new RuntimeException("Token is invalid or has already been used"));

        if (resetToken.getExpiryDate().isBefore(LocalDateTime.now())) {
            tokenRepository.delete(resetToken);
            throw new RuntimeException("Token has expired. Please request a new one");
        }

        return resetToken;
    }

    public void deleteToken(PasswordResetToken token) {
        tokenRepository.delete(token);
    }

    private ForgotPasswordResponseDto sendResetEmail(String to, String token) {
        String resetLink = frontendUrl + "/reset-password?token=" + token;
        String genericMessage = "If that email exists, a reset link has been sent";

        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(to);
        if (mailFrom != null && !mailFrom.isBlank()) {
            message.setFrom(mailFrom);
        }
        message.setSubject("Reset your password");
        message.setText("Click the link below to reset your password (valid for 15 minutes):\n\n" + resetLink
                + "\n\nIf you did not request this, ignore this email.");
        try {
            mailSender.send(message);
            log.info("Password reset email sent to {}", to);
            return new ForgotPasswordResponseDto(genericMessage, null);
        } catch (Exception ex) {
            // Keep forgot-password responses generic so local SMTP issues do not break the UX.
            log.warn("Failed to send password reset email to {}: {}", to, ex.getMessage());
            log.info("Password reset link for {}: {}", to, resetLink);
            if (exposeLinkOnMailFailure && isLocalFrontend()) {
                return new ForgotPasswordResponseDto(genericMessage, resetLink);
            }
            return new ForgotPasswordResponseDto(genericMessage, null);
        }
    }

    private boolean isLocalFrontend() {
        if (frontendUrl == null) {
            return false;
        }
        String normalized = frontendUrl.toLowerCase();
        return normalized.contains("localhost") || normalized.contains("127.0.0.1");
    }
}
