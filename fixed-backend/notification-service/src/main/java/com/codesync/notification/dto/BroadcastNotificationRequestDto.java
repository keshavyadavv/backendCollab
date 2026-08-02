package com.codesync.notification.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class BroadcastNotificationRequestDto {
    @NotBlank
    private String type;

    @NotBlank
    private String message;

    private String deepLinkUrl;

    private List<Integer> recipientIds;
}
