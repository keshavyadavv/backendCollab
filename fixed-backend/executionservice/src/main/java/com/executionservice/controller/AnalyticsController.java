package com.executionservice.controller;

import com.executionservice.dto.ExecutionAnalyticsDto;
import com.executionservice.dto.ExecutionPlatformAnalyticsDto;
import com.executionservice.service.impl.ExecutionAnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/executions/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final ExecutionAnalyticsService executionAnalyticsService;

    @GetMapping("/user/{userId}")
    public ResponseEntity<ExecutionAnalyticsDto> getUserAnalytics(
            @PathVariable Integer userId,
            @RequestHeader(value = "X-Role", required = false) String role,
            @RequestHeader(value = "X-User-Id", required = false) String authenticatedUserId) {
        validateAccess(userId, role, authenticatedUserId);
        return ResponseEntity.ok(executionAnalyticsService.getUserAnalytics(userId));
    }

    @GetMapping("/platform")
    public ResponseEntity<ExecutionPlatformAnalyticsDto> getPlatformAnalytics(
            @RequestHeader(value = "X-Role", required = false) String role) {
        if (role != null && !"ADMIN".equalsIgnoreCase(role) && !"SUPER_ADMIN".equalsIgnoreCase(role)) {
            throw new IllegalArgumentException("Only admins can access platform execution analytics");
        }
        return ResponseEntity.ok(executionAnalyticsService.getPlatformAnalytics());
    }

    private void validateAccess(Integer userId, String role, String authenticatedUserId) {
        if ("ADMIN".equalsIgnoreCase(role) || "SUPER_ADMIN".equalsIgnoreCase(role)) {
            return;
        }
        if (authenticatedUserId == null || authenticatedUserId.isBlank()) {
            return;
        }
        if (!String.valueOf(userId).equals(authenticatedUserId)) {
            throw new IllegalArgumentException("You can only access your own execution analytics");
        }
    }
}
