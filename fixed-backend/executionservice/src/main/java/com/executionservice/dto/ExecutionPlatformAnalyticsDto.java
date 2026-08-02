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
public class ExecutionPlatformAnalyticsDto {
    private long totalRuns;
    private long successfulRuns;
    private long failedRuns;
    private long paymentsCompleted;
    private long totalRunsPurchased;
    private BigDecimal totalRevenue;
    private List<MetricPointDto> activity;
}
