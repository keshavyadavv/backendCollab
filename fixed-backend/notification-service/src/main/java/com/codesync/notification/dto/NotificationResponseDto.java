package com.codesync.notification.dto;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class NotificationResponseDto {

    private Long notificationId;
    private Integer actorId;
    private Integer recipientId;
    private String relatedId;
    private String type;
    private String message;
    private String deepLinkUrl;
    private Boolean isRead;
    private Boolean broadcast;
    private LocalDateTime createdAt;
}
