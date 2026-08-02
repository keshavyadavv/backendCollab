package com.codesync.auth.dto;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class AdminUserSummaryDto {
    private Integer userId;
    private String userName;
    private String email;
    private String fullName;
    private String role;
    private Boolean active;
    private String provider;
    private LocalDateTime createdAt;
}
