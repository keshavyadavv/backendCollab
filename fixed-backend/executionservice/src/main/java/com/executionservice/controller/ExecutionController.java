package com.executionservice.controller;

import com.executionservice.dto.ApiResponse;
import com.executionservice.dto.ExecutionRequestDto;
import com.executionservice.dto.ExecutionResponseDto;
import com.executionservice.dto.ExecutionStatsDto;
import com.executionservice.entity.ExecutionJob;
import com.executionservice.exception.ExecutionAccessDeniedException;
import com.executionservice.mapper.ExecutionMapper;
import com.executionservice.service.ExecutionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RequiredArgsConstructor
@Slf4j
@RequestMapping("/api/executions")
@RestController
public class ExecutionController {

    private final ExecutionService executionService;

    /**
     * FIXED: Synchronous execution endpoint.
     * Runs code, waits for completion, returns full output in one response.
     * Status: SUCCESS | FAILED | ERROR
     */
    @PostMapping("/run")
    public ResponseEntity<ApiResponse<ExecutionResponseDto>> runCode(
            @Valid @RequestBody ExecutionRequestDto dto,
            @RequestHeader(value = "X-Role", required = false) String role,
            @RequestHeader(value = "X-User-Id", required = false) String authenticatedUserId) {
        if (!hasDeveloperAccess(role)) {
            throw new ExecutionAccessDeniedException("Only developers or admins can run code from this endpoint.");
        }
        if (dto.getUserId() == null) {
            throw new IllegalArgumentException("Developer executions require a user id.");
        }
        validateUserIdentity(dto.getUserId(), authenticatedUserId);
        log.info("Sync run request: language={} user={}", dto.getLanguage(), dto.getUserId());
        ExecutionJob job = ExecutionMapper.toEntity(dto);
        job.setActorType("DEVELOPER");
        ExecutionJob result = executionService.runSynchronously(job);
        return ResponseEntity.ok(ApiResponse.success("Execution completed", ExecutionMapper.toResponse(result)));
    }

    @PostMapping("/guest/run")
    public ResponseEntity<ApiResponse<ExecutionResponseDto>> runGuestCode(
            @Valid @RequestBody ExecutionRequestDto dto) {
        throw new ExecutionAccessDeniedException("Guest users can only view public projects. Code execution is available for developer accounts only.");
    }

    // Submit execution (async) – kept for backward compat
    @PostMapping("/submit")
    public ResponseEntity<ApiResponse<ExecutionResponseDto>> submitExecution(
            @Valid @RequestBody ExecutionRequestDto dto) {
        ExecutionJob job = ExecutionMapper.toEntity(dto);
        ExecutionJob saved = executionService.submitExecution(job);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Execution job submitted successfully", ExecutionMapper.toResponse(saved)));
    }

    // Get job by ID (for polling)
    @GetMapping("/{jobId}")
    public ResponseEntity<ApiResponse<ExecutionResponseDto>> getJobById(
            @PathVariable String jobId) {
        ExecutionResponseDto dto = executionService.getJobById(jobId)
                .map(ExecutionMapper::toResponse)
                .orElseThrow(() -> new com.executionservice.exception.ResourceNotFoundException("Job not found: " + jobId));
        return ResponseEntity.ok(ApiResponse.success("Job fetched successfully", dto));
    }

    @GetMapping("/user/{userId}")
    public ResponseEntity<ApiResponse<List<ExecutionResponseDto>>> getExecutionsByUser(
            @PathVariable int userId) {
        List<ExecutionJob> list = executionService.getExecutionsByUser(userId);
        List<ExecutionResponseDto> res = list.stream().map(ExecutionMapper::toResponse).toList();
        return ResponseEntity.ok(ApiResponse.success("Executions fetched for user " + userId, res));
    }

    @GetMapping("/project/{projectId}")
    public ResponseEntity<ApiResponse<List<ExecutionResponseDto>>> getExecutionsByProject(
            @PathVariable int projectId) {
        List<ExecutionJob> list = executionService.getExecutionsByProject(projectId);
        List<ExecutionResponseDto> res = list.stream().map(ExecutionMapper::toResponse).toList();
        return ResponseEntity.ok(ApiResponse.success("Executions fetched for project " + projectId, res));
    }

    @PostMapping("/{jobId}/cancel")
    public ResponseEntity<ApiResponse<Void>> cancelExecution(@PathVariable String jobId) {
        executionService.getJobById(jobId)
                .orElseThrow(() -> new com.executionservice.exception.ResourceNotFoundException("Job not found: " + jobId));
        executionService.cancelExecution(jobId);
        return ResponseEntity.ok(ApiResponse.success("Execution job " + jobId + " cancelled successfully"));
    }

    @GetMapping("/{jobId}/result")
    public ResponseEntity<ApiResponse<ExecutionResponseDto>> getExecutionResult(@PathVariable String jobId) {
        ExecutionResponseDto dto = ExecutionMapper.toResponse(executionService.getExecutionResult(jobId));
        return ResponseEntity.ok(ApiResponse.success("Execution result fetched", dto));
    }

    @GetMapping("/languages")
    public ResponseEntity<ApiResponse<List<String>>> getSupportedLanguages() {
        return ResponseEntity.ok(ApiResponse.success("Supported languages fetched", executionService.getSupportedLanguages()));
    }

    @GetMapping("/stats/user/{userId}")
    public ResponseEntity<ApiResponse<ExecutionStatsDto>> getExecutionStats(@PathVariable int userId) {
        return ResponseEntity.ok(ApiResponse.success("Execution stats fetched", executionService.getExecutionStats(userId)));
    }

    private void validateUserIdentity(Integer requestedUserId, String authenticatedUserId) {
        if (authenticatedUserId == null || authenticatedUserId.isBlank()) return;
        try {
            int parsed = Integer.parseInt(authenticatedUserId);
            if (!requestedUserId.equals(parsed)) {
                throw new ExecutionAccessDeniedException("User mismatch detected for execution request.");
            }
        } catch (NumberFormatException ignored) {
            // If claim header is malformed, keep backward compatibility for now.
        }
    }

    private boolean hasDeveloperAccess(String role) {
        return role != null && ("DEVELOPER".equalsIgnoreCase(role)
                || "ADMIN".equalsIgnoreCase(role)
                || "SUPER_ADMIN".equalsIgnoreCase(role));
    }
}
