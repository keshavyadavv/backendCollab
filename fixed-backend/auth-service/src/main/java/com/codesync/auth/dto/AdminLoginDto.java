package com.codesync.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class AdminLoginDto {
    @NotBlank(message = "Admin username is required")
    @Pattern(
            regexp = "^[A-Za-z][A-Za-z0-9_]{2,29}$",
            message = "Admin username must start with a letter and use only letters, numbers, and underscores (3-30 characters)"
    )
    private String username;

    @NotBlank(message = "Admin password is required")
    private String password;
}
