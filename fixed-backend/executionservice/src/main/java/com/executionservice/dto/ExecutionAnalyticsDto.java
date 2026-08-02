package com.executionservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExecutionAnalyticsDto {
    private Integer userId;
    private long totalRuns;
    private long successfulRuns;
    private long failedRuns;
    private long paymentsCompleted;
    private long totalRunsPurchased;
    private BigDecimal totalSpent;
    private long contributionScore;
    private List<MetricPointDto> activity;
}
