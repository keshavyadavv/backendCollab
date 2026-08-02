package com.codesync.collab.feignclient;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.Map;

@FeignClient(name = "editor-service", url = "${editor.service.url:http://localhost:8483}")
public interface FileClient {

    @GetMapping("/api/files/{fileId}/content")
    String getFileContent(@PathVariable("fileId") Integer fileId);

    @PutMapping("/api/files/{fileId}/content")
    void updateFileContent(@PathVariable("fileId") Integer fileId, @RequestBody Map<String, Object> request);
}
