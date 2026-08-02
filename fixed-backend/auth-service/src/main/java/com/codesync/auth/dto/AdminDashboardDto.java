package com.codesync.auth.dto;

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
public class AdminDashboardDto {
    private long totalUsers;
    private long activeUsers;
    private long adminUsers;
    private long developerUsers;
    private long totalProjects;
    private long activeProjects;
    private long totalRuns;
    private long successfulRuns;
    private BigDecimal totalRevenue;
    private List<MetricPointDto> signupTrend;
    private List<MetricPointDto> runTrend;
    private List<DeveloperAnalyticsDto> developers;
}
