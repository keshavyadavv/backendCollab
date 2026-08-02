package com.codesync.auth.feign;

import com.codesync.auth.dto.ProjectAnalyticsDto;
import com.codesync.auth.dto.ProjectPlatformAnalyticsDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "project-service", url = "${project.service.url:http://localhost:8962}")
public interface ProjectAnalyticsClient {

    @GetMapping("/api/project/analytics/user/{userId}")
    ProjectAnalyticsDto getUserAnalytics(@PathVariable("userId") Integer userId);

    @GetMapping("/api/project/analytics/platform")
    ProjectPlatformAnalyticsDto getPlatformAnalytics();
}
