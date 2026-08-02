package com.codesync.comment.feignclient;

import com.codesync.comment.dto.ProjectMemberResponseDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

@FeignClient(name = "project-service", url = "${project.service.url:http://localhost:8962}")
public interface ProjectClient {

    @GetMapping("/api/project/{projectId}/members")
    List<ProjectMemberResponseDto> getProjectMembers(@PathVariable("projectId") Integer projectId);
}
