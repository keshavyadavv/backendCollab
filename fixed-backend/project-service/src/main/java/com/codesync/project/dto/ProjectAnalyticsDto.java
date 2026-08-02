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
public class ProjectAnalyticsDto {
    private Integer userId;
    private long ownedProjects;
    private long memberProjects;
    private long archivedProjects;
    private long publicProjects;
    private long totalStars;
    private long totalForks;
    private long contributionScore;
    private List<MetricPointDto> activity;
}
