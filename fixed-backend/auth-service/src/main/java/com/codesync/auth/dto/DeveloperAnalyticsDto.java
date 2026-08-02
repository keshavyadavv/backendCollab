package com.codesync.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeveloperAnalyticsDto {
    private AdminUserSummaryDto user;
    private ProjectAnalyticsDto projectAnalytics;
    private CollabAnalyticsDto collabAnalytics;
    private ExecutionAnalyticsDto executionAnalytics;
    private long totalContributionScore;
}
