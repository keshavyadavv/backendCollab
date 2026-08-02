package com.codesync.collab.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CollabPlatformAnalyticsDto {
    private long totalSessions;
    private long activeSessions;
    private long totalParticipants;
    private List<MetricPointDto> activity;
}
