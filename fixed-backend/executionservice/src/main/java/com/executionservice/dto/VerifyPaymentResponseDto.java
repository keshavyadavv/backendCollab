package com.executionservice.dto;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class VerifyPaymentResponseDto {
    private final String status;
    private final String paymentId;
    private final String orderId;
    private final Integer creditedRuns;
    private final UserCreditsDto wallet;
}
