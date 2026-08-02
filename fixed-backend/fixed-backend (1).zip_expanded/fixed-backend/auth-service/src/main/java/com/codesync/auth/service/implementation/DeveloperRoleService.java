package com.codesync.auth.service.implementation;

import java.io.IOException;

import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.codesync.auth.dto.RegisterDeveloperDto;
import com.codesync.auth.entity.DeveloperApplicationReceived;
import com.codesync.auth.repository.DeveloperApplication;

import jakarta.mail.internet.MimeMessage;
import lombok.AllArgsConstructor;

@Service
@AllArgsConstructor
public class DeveloperRoleService {

    private DeveloperApplication developerApplication;
    private JavaMailSender mailSender;

    // ---- Developer submits initial application ----
    public String registerDeveloperApplications(RegisterDeveloperDto registerDeveloperDto) {

        if (developerApplication.findByEmail(registerDeveloperDto.getEmail()).isPresent()) {
            return "Your Application already exists in the database. Please wait for admin approval.";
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
            e.printStackTrace();
            System.out.println("Problem with resume pdf part");
        }
        entity.setCompanyName(registerDeveloperDto.getCompanyName());

        developerApplication.save(entity);
        generateMailToAdmin(registerDeveloperDto);
        return "Your Application Registered successfully — now wait for Admin approval.";
    }

    /**
     * Mail sent to admin contains two links:
     *   Approve → frontend /admin/action?action=approve&email=...
     *   Reject  → frontend /admin/action?action=reject&email=...
     *
     * Both links bring the admin to the login page first (the frontend
     * checks auth and redirects to the action URL after login).
     */
    public void generateMailToAdmin(RegisterDeveloperDto registerDeveloperDto) {
        try {
            String adminEmail = "am3410352@gmail.com";

            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true);

            helper.setTo(adminEmail);
            helper.setSubject("New Developer Application Received");

            String htmlBody = "<html><body>"
                    + "<h2>New Developer Application</h2>"
                    + "<p><strong>Name:</strong> " + registerDeveloperDto.getName() + "</p>"
                    + "<p><strong>Email:</strong> " + registerDeveloperDto.getEmail() + "</p>"
                    + "<p><strong>Company:</strong> " + registerDeveloperDto.getCompanyName() + "</p>"
                    + "<br>"
                    + "<p>Please log in to your Admin Dashboard (http://localhost:3000/admin) to manually review and explicitly approve or reject this applicant.</p>"
                    + "<br><br><p>Regards,<br>CodeSync System</p>"
                    + "</body></html>";

            helper.setText(htmlBody, true); // true = HTML

            // Attach resume PDF
            helper.addAttachment(
                    registerDeveloperDto.getResume().getOriginalFilename(),
                    registerDeveloperDto.getResume());

            mailSender.send(mimeMessage);

        } catch (Exception e) {
            throw new RuntimeException("Failed to send email to admin", e);
        }
    }

    // ---- Admin approves: send approval mail to developer ----
    public String generateMailToDeveloper(String to) {
        String registrationLink = "http://localhost:3000/register-developer?email=" + to;

        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(to);
        message.setSubject("Congratulations! You are Selected as Developer at CodeSync 🎉");

        String body = "Dear Developer,\n\n"
                + "Congratulations! 🎉\n\n"
                + "You have been selected as a Developer for CodeSync.\n\n"
                + "To complete your registration and set your username & password, please visit:\n\n"
                + registrationLink + "\n\n"
                + "Welcome aboard! 🚀\n\n"
                + "Best Regards,\nCodeSync Team";

        message.setText(body);
        mailSender.send(message);

        return "Approval mail sent to the developer.";
    }

    // ---- Admin rejects: remove application from DB ----
    public String rejectHandler(String email) {
        return developerApplication.findByEmail(email).map(app -> {
            developerApplication.delete(app);
            return "Developer application rejected and removed from database.";
        }).orElse("No application found for that email.");
    }
}
