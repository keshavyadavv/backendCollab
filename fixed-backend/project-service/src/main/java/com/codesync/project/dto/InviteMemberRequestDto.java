package com.codesync.project.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class InviteMemberRequestDto {

    private String email;
    private String username;

    @NotBlank(message = "Member role is required")
    private String role;
}
