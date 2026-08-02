package com.codesync.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class RoleUpdateResponseDto {
    private Integer userId;
    private String userName;
    private String role;
    private Boolean active;
    private String message;
}
