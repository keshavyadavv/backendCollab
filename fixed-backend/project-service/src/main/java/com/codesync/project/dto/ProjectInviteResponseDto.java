package com.codesync.project.dto;

import java.time.LocalDateTime;

import lombok.Data;

@Data
public class ProjectInviteResponseDto {

    private Long inviteId;
    private Integer projectId;
    private Integer invitedByUserId;
    private String invitedByUserName;
    private Integer recipientUserId;
    private String recipientUserName;
    private String recipientEmail;
    private String role;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime respondedAt;
}
