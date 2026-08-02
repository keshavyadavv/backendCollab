package com.codesync.auth.service.implementation;

import com.codesync.auth.dto.ApprovalResultDto;
import com.codesync.auth.entity.DeveloperApplicationReceived;
import com.codesync.auth.exceptionhandler.UserNotFoundException;
import com.codesync.auth.repository.DeveloperApplication;
import com.codesync.auth.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeveloperRoleServiceTest {

    @Mock
    private DeveloperApplication developerApplication;

    @Mock
    private UserRepository userRepository;

    @Mock
    private JavaMailSender mailSender;

    @InjectMocks
    private DeveloperRoleService developerRoleService;

    @Test
    void generateMailToDeveloperReturnsManualLinkWhenMailSendFails() {
        DeveloperApplicationReceived application = application();
        when(developerApplication.findByEmail("thiskeshav@gmail.com")).thenReturn(Optional.of(application));
        org.mockito.Mockito.doThrow(new MailAuthenticationException("Authentication failed"))
                .when(mailSender).send(any(org.springframework.mail.SimpleMailMessage.class));

        ApprovalResultDto result = developerRoleService.generateMailToDeveloper("thiskeshav@gmail.com");

        assertThat(result.isEmailSent()).isFalse();
        assertThat(result.getRegistrationLink()).contains("register-developer?email=thiskeshav@gmail.com");
        assertThat(result.getMessage()).contains("email could not be sent");
        assertThat(application.getStatus()).isEqualTo("APPROVED");
        verify(developerApplication).save(application);
    }

    @Test
    void generateMailToDeveloperReturnsAlreadyRegisteredWhenUserExistsWithoutPendingApplication() {
        when(developerApplication.findByEmail("thiskeshav@gmail.com")).thenReturn(Optional.empty());
        when(userRepository.existsByEmail("thiskeshav@gmail.com")).thenReturn(true);

        ApprovalResultDto result = developerRoleService.generateMailToDeveloper("thiskeshav@gmail.com");

        assertThat(result.isEmailSent()).isFalse();
        assertThat(result.getMessage()).contains("already registered");
        verify(mailSender, never()).send(any(org.springframework.mail.SimpleMailMessage.class));
    }

    @Test
    void generateMailToDeveloperThrowsWhenNoPendingApplicationAndNoUserExists() {
        when(developerApplication.findByEmail("missing@gmail.com")).thenReturn(Optional.empty());
        when(userRepository.existsByEmail("missing@gmail.com")).thenReturn(false);

        assertThatThrownBy(() -> developerRoleService.generateMailToDeveloper("missing@gmail.com"))
                .isInstanceOf(UserNotFoundException.class)
                .hasMessageContaining("No pending developer application found");
    }

    @Test
    void generateMailToDeveloperReturnsExistingApprovalWhenAlreadyApproved() {
        DeveloperApplicationReceived application = application();
        application.setStatus("APPROVED");
        when(developerApplication.findByEmail("thiskeshav@gmail.com")).thenReturn(Optional.of(application));

        ApprovalResultDto result = developerRoleService.generateMailToDeveloper("thiskeshav@gmail.com");

        assertThat(result.isEmailSent()).isFalse();
        assertThat(result.getMessage()).contains("already approved");
        verify(mailSender, never()).send(any(org.springframework.mail.SimpleMailMessage.class));
    }

    @Test
    void generateMailToDeveloperMarksApplicationApprovedBeforeSendingMail() {
        DeveloperApplicationReceived application = application();
        when(developerApplication.findByEmail("thiskeshav@gmail.com")).thenReturn(Optional.of(application));

        ApprovalResultDto result = developerRoleService.generateMailToDeveloper("thiskeshav@gmail.com");

        assertThat(result.isEmailSent()).isTrue();
        assertThat(application.getStatus()).isEqualTo("APPROVED");
        verify(developerApplication).save(application);
    }

    private static DeveloperApplicationReceived application() {
        DeveloperApplicationReceived application = new DeveloperApplicationReceived();
        application.setId(1);
        application.setEmail("thiskeshav@gmail.com");
        application.setName("Keshav");
        application.setCompanyName("CodeSync");
        application.setStatus("PENDING");
        return application;
    }
}
