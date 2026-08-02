package com.executionservice.dto;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class CreditPlanDto {
    private final String planCode;
    private final String name;
    private final String description;
    private final Integer amountPaise;
    private final Integer amountRupees;
    private final Integer runsIncluded;
}
