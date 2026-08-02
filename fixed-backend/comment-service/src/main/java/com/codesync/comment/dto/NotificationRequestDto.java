package com.codesync.comment.dto;

import lombok.Data;

@Data
public class NotificationRequestDto {

    private Integer actorId;
    private Integer recipientId;
    private String relatedId;
    private String type;
    private String message;
    private String deepLinkUrl;
}
