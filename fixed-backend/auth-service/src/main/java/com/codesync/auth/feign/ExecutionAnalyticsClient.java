package com.codesync.auth.feign;

import com.codesync.auth.dto.ExecutionAnalyticsDto;
import com.codesync.auth.dto.ExecutionPlatformAnalyticsDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "execution-service", url = "${execution.service.url:http://localhost:7086}")
public interface ExecutionAnalyticsClient {

    @GetMapping("/api/executions/analytics/user/{userId}")
    ExecutionAnalyticsDto getUserAnalytics(@PathVariable("userId") Integer userId);

    @GetMapping("/api/executions/analytics/platform")
    ExecutionPlatformAnalyticsDto getPlatformAnalytics();
}
