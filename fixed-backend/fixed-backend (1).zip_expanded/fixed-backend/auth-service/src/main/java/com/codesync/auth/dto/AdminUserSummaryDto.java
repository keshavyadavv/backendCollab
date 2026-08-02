package com.codesync.auth.dto;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class AdminUserSummaryDto {
    private Integer userId;
    private String userName;
    private String fullName;
    private String email;
    private String role;
    private String provider;
    private Boolean active;
    private LocalDateTime createdAt;
}
