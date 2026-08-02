package com.codesync.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class LoginUserDto {

	@NotBlank(message = "Username is required")
    @Pattern(
            regexp = "^[A-Za-z][A-Za-z0-9_]{2,19}$",
            message = "Username must start with a letter and use only letters, numbers, and underscores (3-20 characters)"
        )
    private String userName; 
    @NotBlank(message = "Password is required")
    private String password;
}
