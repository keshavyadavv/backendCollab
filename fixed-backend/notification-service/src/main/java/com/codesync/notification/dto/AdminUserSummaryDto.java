package com.codesync.notification.dto;

import lombok.Data;

@Data
public class AdminUserSummaryDto {

    private Integer userId;
    private String userName;
    private String email;
    private Boolean active;
}
