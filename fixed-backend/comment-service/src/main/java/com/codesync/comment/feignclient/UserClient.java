package com.codesync.comment.feignclient;

import com.codesync.comment.dto.UserProfileDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(name = "auth-service", url = "${auth.service.url:http://localhost:8290}")
public interface UserClient {

    @GetMapping("/api/auth/users/search")
    List<UserProfileDto> searchUsers(@RequestParam("username") String username);
}
