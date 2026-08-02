package com.codesync.project.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProjectInvite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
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
