package com.codesync.project.feignclient;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import com.codesync.project.dto.NotificationRequestDto;

@FeignClient(name = "notification-service", url = "${notification.service.url:http://localhost:8088}")
public interface NotificationClient {

    @PostMapping("/api/notifications")
    void createNotification(@RequestBody NotificationRequestDto requestDto);
}
