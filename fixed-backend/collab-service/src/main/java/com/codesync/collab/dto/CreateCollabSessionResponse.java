package com.codesync.collab.dto;

import java.time.LocalDateTime;

import lombok.Data;

@Data
public class CreateCollabSessionResponse {

    private String sessionId;
    private Integer projectId;
    private Integer fileId;
    private Integer ownerId;

    private String language;
    private String status;
    private Integer maxParticipants;
    private Integer activeEditorUserId;

    private Boolean isPasswordProtected;
    private LocalDateTime createdAt;
}
