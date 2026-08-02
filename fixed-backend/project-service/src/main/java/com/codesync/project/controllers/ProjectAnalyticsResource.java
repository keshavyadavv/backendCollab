package com.codesync.project.controllers;

import com.codesync.project.dto.ProjectAnalyticsDto;
import com.codesync.project.dto.ProjectPlatformAnalyticsDto;
import com.codesync.project.service.implementation.ProjectAnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/project/analytics")
@RequiredArgsConstructor
public class ProjectAnalyticsResource {

    private final ProjectAnalyticsService projectAnalyticsService;

    @GetMapping("/user/{userId}")
    public ResponseEntity<ProjectAnalyticsDto> getUserAnalytics(@PathVariable Integer userId) {
        return ResponseEntity.ok(projectAnalyticsService.getUserAnalytics(userId));
    }

    @GetMapping("/platform")
    public ResponseEntity<ProjectPlatformAnalyticsDto> getPlatformAnalytics() {
        return ResponseEntity.ok(projectAnalyticsService.getPlatformAnalytics());
    }
}
