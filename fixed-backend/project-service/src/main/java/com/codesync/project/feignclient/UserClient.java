package com.codesync.project.feignclient;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "auth-service", url = "${auth.service.url:http://localhost:8290}")
public interface UserClient {

	@GetMapping("/api/auth/users/by-username")
	Long getUserIdByUsername(

			@RequestParam("username") String username);

	@GetMapping("/api/auth/users/by-email")
	Long getUserIdByEmail(@RequestParam("email") String email);
}
