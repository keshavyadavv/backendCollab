package com.codesync.collab.feignclient;

import com.codesync.collab.dto.UserProfileSummary;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "auth-service", url = "${auth.service.url:http://localhost:8290}")
public interface UserClient {

    @GetMapping("/api/auth/users/by-username")
    Long getUserIdByUsername(
            
            @RequestParam("username") String username
    );

    @GetMapping("/api/auth/profile/{userId}")
    UserProfileSummary getProfile(@PathVariable("userId") Integer userId);
}
