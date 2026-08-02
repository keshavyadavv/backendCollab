package com.codesync.auth.feign;

import com.codesync.auth.dto.CollabAnalyticsDto;
import com.codesync.auth.dto.CollabPlatformAnalyticsDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "collab-service", url = "${collab.service.url:http://localhost:8084}")
public interface CollabAnalyticsClient {

    @GetMapping("/api/sessions/analytics/user/{userId}")
    CollabAnalyticsDto getUserAnalytics(@PathVariable("userId") Integer userId);

    @GetMapping("/api/sessions/analytics/platform")
    CollabPlatformAnalyticsDto getPlatformAnalytics();
}
