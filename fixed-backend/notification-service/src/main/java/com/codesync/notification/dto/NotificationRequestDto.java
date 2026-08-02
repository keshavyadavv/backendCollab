package com.codesync.notification.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class NotificationRequestDto {

    private Integer actorId;

    @NotNull
    private Integer recipientId;

    private String relatedId;

    @NotBlank
    private String type;

    @NotBlank
    private String message;

    private String deepLinkUrl;
}
