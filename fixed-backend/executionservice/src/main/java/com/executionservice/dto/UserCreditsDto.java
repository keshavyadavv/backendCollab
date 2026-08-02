package com.executionservice.dto;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class UserCreditsDto {
    private final Integer userId;
    private final Integer credits;
    private final Integer runsRemaining;
    private final Integer totalRunsPurchased;
    private final Integer totalRunsUsed;
    private final boolean canRun;
}
