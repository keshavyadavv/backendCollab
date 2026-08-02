package com.codesync.auth.service.implementation;

import java.io.IOException;

import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.codesync.auth.dto.ApprovalResultDto;
import com.codesync.auth.dto.RegisterDeveloperDto;
import com.codesync.auth.entity.DeveloperApplicationReceived;
import com.codesync.auth.exceptionhandler.UserNotFoundException;
import com.codesync.auth.repository.DeveloperApplication;
import com.codesync.auth.repository.UserRepository;

import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class DeveloperRoleService {

    private final DeveloperApplication developerApplication;
    private final UserRepository userRepository;
    private final JavaMailSender mailSender;

    @Value("${spring.mail.username:}")
    private String mailFrom;

    @Value("${app.frontend-url:http://localhost:3000}")
    private String frontendUrl;

    @Value("${app.admin.email:}")
    private String adminEmail;

    public String registerDeveloperApplications(RegisterDeveloperDto registerDeveloperDto) {
        if (userRepository.existsByEmail(registerDeveloperDto.getEmail())) {
            return "A developer account already exists for this email. Please sign in.";
        }

        DeveloperApplicationReceived existingApplication = developerApplication.findByEmail(registerDeveloperDto.getEmail()).orElse(null);
        if (existingApplication != null) {
            if ("APPROVED".equalsIgnoreCase(existingApplication.getStatus())) {
                return "Your application is already approved. Please complete developer registration from the approval link.";
            }
            return "Your application is already in review. Please wait for admin approval.";
        }

        DeveloperApplicationReceived entity = new DeveloperApplicationReceived();
        entity.setName(registerDeveloperDto.getName());
        entity.setEmail(registerDeveloperDto.getEmail());

        MultipartFile resume = registerDeveloperDto.getResume();
        if (resume.isEmpty()) {
            return "Resume file is empty";
        }
        if (!"application/pdf".equals(resume.getContentType())) {
            return "Only PDF files are allowed";
        }

        try {
            entity.setResumePdf(resume.getBytes());
        } catch (IOException e) {
            throw new RuntimeException("Unable to process resume PDF", e);
        }

        entity.setCompanyName(registerDeveloperDto.getCompanyName());
        entity.setStatus("PENDING");

        developerApplication.save(entity);
        generateMailToAdmin(registerDeveloperDto);
        return "Your application was submitted successfully. Please wait for admin approval.";
    }

    public void generateMailToAdmin(RegisterDeveloperDto registerDeveloperDto) {
        try {
            if (adminEmail == null || adminEmail.isBlank()) {
                log.warn("Admin email not configured. Skipping developer application notification.");
                return;
            }

            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true);

            helper.setTo(adminEmail);
            if (mailFrom != null && !mailFrom.isBlank()) {
                helper.setFrom(mailFrom);
            }
            helper.setSubject("New Developer Application Received");

            String htmlBody = "<html><body>"
                    + "<h2>New Developer Application</h2>"
                    + "<p><strong>Name:</strong> " + registerDeveloperDto.getName() + "</p>"
                    + "<p><strong>Email:</strong> " + registerDeveloperDto.getEmail() + "</p>"
                    + "<p><strong>Company:</strong> " + registerDeveloperDto.getCompanyName() + "</p>"
                    + "<br>"
                    + "<p>Please log in to your Admin Dashboard at <a href=\"" + frontendUrl + "/admin/login\">" + frontendUrl + "/admin/login</a> to review and approve or reject this applicant.</p>"
                    + "<br><br><p>Regards,<br>CodeSync System</p>"
                    + "</body></html>";

            helper.setText(htmlBody, true);
            helper.addAttachment(
                    registerDeveloperDto.getResume().getOriginalFilename(),
                    registerDeveloperDto.getResume());

            mailSender.send(mimeMessage);
        } catch (Exception e) {
            log.warn("Failed to send developer application email to admin: {}", e.getMessage());
        }
    }

    public ApprovalResultDto generateMailToDeveloper(String email) {
        DeveloperApplicationReceived application = developerApplication.findByEmail(email).orElse(null);
        String registrationLink = frontendUrl + "/register-developer?email=" + email;

        if (application == null) {
            if (userRepository.existsByEmail(email)) {
                return new ApprovalResultDto(
                        "Developer is already registered for this email.",
                        registrationLink,
                        false);
            }
            throw new UserNotFoundException("No pending developer application found for email: " + email);
        }

        if ("APPROVED".equalsIgnoreCase(application.getStatus())) {
            return new ApprovalResultDto(
                    "Application already approved. Share the registration link with the developer.",
                    registrationLink,
                    false);
        }

        application.setStatus("APPROVED");
        developerApplication.save(application);

        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(email);
        if (mailFrom != null && !mailFrom.isBlank()) {
            message.setFrom(mailFrom);
        }
        message.setSubject("Congratulations! You are selected as a developer at CodeSync");
        message.setText(
                "Dear Developer,\n\n"
                        + "Congratulations!\n\n"
                        + "You have been selected as a Developer for CodeSync.\n\n"
                        + "To complete your developer registration and set your username and password, please visit:\n\n"
                        + registrationLink + "\n\n"
                        + "After registration, sign in from the developer login page.\n\n"
                        + "Welcome aboard!\n\n"
                        + "Best regards,\nCodeSync Team");

        try {
            mailSender.send(message);
            return new ApprovalResultDto(
                    "Approval mail sent to developer. They can now complete registration.",
                    registrationLink,
                    true);
        } catch (MailException ex) {
            log.warn("Failed to send approval email to {}: {}", email, ex.getMessage());
            return new ApprovalResultDto(
                    "Application approved, but the email could not be sent. Share the registration link manually.",
                    registrationLink,
                    false);
        }
    }

    public String rejectHandler(String email) {
        return developerApplication.findByEmail(email).map(app -> {
            developerApplication.delete(app);
            return "Developer application rejected and removed from pending list.";
        }).orElseThrow(() -> new UserNotFoundException("No pending developer application found for email: " + email));
    }
}
