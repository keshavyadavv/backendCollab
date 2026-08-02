package com.executionservice.dto;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class CreatePaymentOrderResponseDto {
    private final String keyId;
    private final String orderId;
    private final Integer amount;
    private final String currency;
    private final String planCode;
    private final Integer runsIncluded;
    private final Integer amountRupees;
}
