package com.codesync.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class ApprovalResultDto {

    private final String message;
    private final String registrationLink;
    private final boolean emailSent;
}
