package com.codesync.notification.feignclient;

import com.codesync.notification.dto.AdminUserSummaryDto;
import com.codesync.notification.dto.UserProfileDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(name = "auth-service", url = "${auth.service.url:http://localhost:8290}")
public interface UserClient {

    @GetMapping("/api/auth/profile/{userId}")
    UserProfileDto getUserProfile(@PathVariable("userId") Integer userId);

    @GetMapping("/api/auth/users/by-username")
    Long getUserIdByUsername(@RequestParam("username") String username);

    @GetMapping("/api/admin/users")
    List<AdminUserSummaryDto> getAllUsers();

    @GetMapping("/api/admin/developers")
    List<AdminUserSummaryDto> getActiveDevelopers();
}
