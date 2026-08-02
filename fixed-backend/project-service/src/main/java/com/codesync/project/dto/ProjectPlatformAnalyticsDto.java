package com.codesync.project.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectPlatformAnalyticsDto {
    private long totalProjects;
    private long activeProjects;
    private long archivedProjects;
    private long publicProjects;
    private long totalStars;
    private long totalForks;
    private List<MetricPointDto> activity;
}
