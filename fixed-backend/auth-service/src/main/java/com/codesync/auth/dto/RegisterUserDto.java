package com.codesync.auth.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegisterUserDto {

	@NotBlank(message = "Username is required")
    @Pattern(
            regexp = "^[A-Za-z][A-Za-z0-9_]{2,19}$",
            message = "Username must start with a letter and use only letters, numbers, and underscores (3-20 characters)"
        )
    private String userName;

    @NotBlank(message = "Email is required")
    @Email(message = "Enter a valid email address")
    @Size(max = 120, message = "Email must be 120 characters or fewer")
    private String email;

    @NotBlank(message = "Password is required")
    @Pattern(
            regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@#$%^&+=!]).{8,64}$",
            message = "Password must be 8-64 characters and include uppercase, lowercase, number, and one of @ # $ % ^ & + = !"
        )
    private String password;

    @NotBlank(message = "Confirm password is required")
    private String confirmPassword;

    @NotBlank(message = "Full name is required")
    @Pattern(
            regexp = "^[A-Za-z][A-Za-z .'-]{2,49}$",
            message = "Full name must be 3-50 characters and use letters, spaces, apostrophes, dots, or hyphens"
    )
    private String fullName;

    @AssertTrue(message = "Confirm password must match password")
    public boolean isPasswordConfirmed() {
        return password != null && password.equals(confirmPassword);
    }
}
