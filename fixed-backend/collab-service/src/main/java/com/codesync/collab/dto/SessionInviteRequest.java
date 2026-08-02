package com.codesync.collab.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SessionInviteRequest {

    @NotNull
    private Integer recipientId;

    private String message;
}
