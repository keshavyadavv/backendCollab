package com.codesync.collab.controller;

import com.codesync.collab.dto.CollabAnalyticsDto;
import com.codesync.collab.dto.CollabPlatformAnalyticsDto;
import com.codesync.collab.service.CollabAnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sessions/analytics")
@RequiredArgsConstructor
public class CollabAnalyticsResource {

    private final CollabAnalyticsService collabAnalyticsService;

    @GetMapping("/user/{userId}")
    public ResponseEntity<CollabAnalyticsDto> getUserAnalytics(@PathVariable Integer userId) {
        return ResponseEntity.ok(collabAnalyticsService.getUserAnalytics(userId));
    }

    @GetMapping("/platform")
    public ResponseEntity<CollabPlatformAnalyticsDto> getPlatformAnalytics() {
        return ResponseEntity.ok(collabAnalyticsService.getPlatformAnalytics());
    }
}
