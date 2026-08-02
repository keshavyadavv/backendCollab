package com.codesync.project.dto;

import java.time.LocalDateTime;

import lombok.Data;

@Data
public class ProjectMemberResponseDto {

    private Long id;
    private Integer projectId;
    private Integer userId;
    private String userName;
    private String role;
    private LocalDateTime joinedAt;
}
