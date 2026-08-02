package com.executionservice.service.impl;

import com.executionservice.dto.ExecutionResult;
import com.executionservice.dto.ExecutionStatsDto;
import com.executionservice.dto.UserCreditsDto;
import com.executionservice.dto.CachedExecutionResult;
import com.executionservice.entity.ExecutionJob;
import com.executionservice.entity.UserCreditWallet;
import com.executionservice.exception.ExecutionQuotaExceededException;
import com.executionservice.exception.ResourceNotFoundException;
import com.executionservice.repository.ExecutionRepository;
import com.executionservice.service.ExecutionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskExecutor;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@RequiredArgsConstructor
public class ExecutionServiceImpl implements ExecutionService {

    private static final int GUEST_RUN_LIMIT = 3;

    private final ExecutionRepository executionRepository;
    private final DockerService dockerService;
    private final TaskExecutor taskExecutor;
    private final UserCreditWalletService walletService;
    private final ExecutionResultCacheService cacheService;

    /**
     * FIXED: Synchronous execution.
     * Runs code immediately, waits for result, saves and returns complete job.
     * This is what the UI uses so it gets output in one request.
     */
    @Override
    @Transactional
    public ExecutionJob runSynchronously(ExecutionJob executionJob) {
        executionJob.setLanguage(dockerService.normalizeDisplayLanguage(executionJob.getLanguage()));
        applyQuotaPolicy(executionJob);
        executionJob.setStatus("RUNNING");
        executionJob.setCreatedAt(LocalDateTime.now());
        executionJob.setJobId(UUID.randomUUID().toString());
        executionJob.setCompletedAt(null);
        executionJob.setStderr("");
        executionJob.setStdout("");
        if (executionJob.getStdin() == null) executionJob.setStdin("");

        ExecutionJob saved = executionRepository.saveAndFlush(executionJob);
        log.info("Sync execution start: jobId={} lang={} user={}", saved.getJobId(), saved.getLanguage(), saved.getUserId());

        try {
            Optional<CachedExecutionResult> cachedResult = cacheService.get(saved);
            if (cachedResult.isPresent()) {
                applyCachedResult(saved, cachedResult.get());
            } else {
                ExecutionResult result = dockerService.runCode(saved);
                String resolvedStderr = result.getStderr();
                if ((resolvedStderr == null || resolvedStderr.isBlank())
                        && result.getErrorMessage() != null
                        && !result.getErrorMessage().isBlank()) {
                    resolvedStderr = result.getErrorMessage();
                }

                saved.setStatus(result.isSuccess() ? "SUCCESS" : "FAILED");
                saved.setStdout(result.getStdout() != null ? result.getStdout() : "");
                saved.setStderr(resolvedStderr != null ? resolvedStderr : "");
                saved.setExitCode(result.getExitCode());
                saved.setExecutionTimeMs(result.getExecutionTimeMs());
                saved.setErrorMessage(result.getErrorMessage());
                saved.setCompletedAt(LocalDateTime.now());
                cacheService.put(saved);
            }

        } catch (Exception e) {
            saved.setStatus("FAILED");
            saved.setStderr(e.getMessage() != null ? e.getMessage() : "Unknown error");
            saved.setErrorMessage(e.getMessage());
            saved.setCompletedAt(LocalDateTime.now());
            log.error("Sync execution failed for job {}", saved.getJobId(), e);
        }

        ExecutionJob completed = executionRepository.saveAndFlush(saved);
        populateQuotaSnapshot(completed);
        log.info("Sync execution done: jobId={} status={} timeMs={}", completed.getJobId(), completed.getStatus(), completed.getExecutionTimeMs());
        return completed;
    }

    @Override
    @Transactional
    public ExecutionJob submitExecution(ExecutionJob executionJob) {
        executionJob.setLanguage(dockerService.normalizeDisplayLanguage(executionJob.getLanguage()));
        applyQuotaPolicy(executionJob);
        executionJob.setStatus("PENDING");
        executionJob.setCreatedAt(LocalDateTime.now());
        executionJob.setJobId(UUID.randomUUID().toString());
        executionJob.setCompletedAt(null);
        executionJob.setStderr("");
        executionJob.setStdout("");
        if (executionJob.getStdin() == null) executionJob.setStdin("");

        ExecutionJob saved = executionRepository.saveAndFlush(executionJob);
        log.info("Submitted async execution job ID: {} for user: {} language: {}", saved.getJobId(), saved.getUserId(), saved.getLanguage());

        String savedJobId = saved.getJobId();
        taskExecutor.execute(() -> executeJobAsync(savedJobId));
        return saved;
    }

    public void executeJobAsync(String jobId) {
        ExecutionJob job = executionRepository.findByJobId(jobId).orElse(null);
        if (job == null) {
            log.error("Async execution: job {} not found in DB", jobId);
            return;
        }
        try {
            job.setStatus("RUNNING");
            executionRepository.saveAndFlush(job);

            ExecutionResult result = dockerService.runCode(job);
            String resolvedStderr = result.getStderr();
            if ((resolvedStderr == null || resolvedStderr.isBlank())
                    && result.getErrorMessage() != null
                    && !result.getErrorMessage().isBlank()) {
                resolvedStderr = result.getErrorMessage();
            }

            job.setStatus(result.isSuccess() ? "SUCCESS" : "FAILED");
            job.setStdout(result.getStdout() != null ? result.getStdout() : "");
            job.setStderr(resolvedStderr != null ? resolvedStderr : "");
            job.setExitCode(result.getExitCode());
            job.setExecutionTimeMs(result.getExecutionTimeMs());
            job.setErrorMessage(result.getErrorMessage());
            job.setCompletedAt(LocalDateTime.now());
            executionRepository.saveAndFlush(job);
            log.info("Completed async execution job: {} status: {}", jobId, job.getStatus());
        } catch (Exception e) {
            job.setStatus("FAILED");
            job.setErrorMessage(e.getMessage());
            job.setCompletedAt(LocalDateTime.now());
            executionRepository.saveAndFlush(job);
            log.error("Async execution failed for job {}", jobId, e);
        }
    }

    @Override
    @Transactional
    public void cancelExecution(String jobId) {
        ExecutionJob job = executionRepository.findByJobId(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Execution job not found: " + jobId));
        if ("CANCELLED".equals(job.getStatus())) throw new IllegalArgumentException("Job already cancelled");
        if ("RUNNING".equals(job.getStatus()) && job.getContainerId() != null) {
            dockerService.killContainer(job.getContainerId());
        }
        job.setStatus("CANCELLED");
        job.setCompletedAt(LocalDateTime.now());
        executionRepository.save(job);
        log.info("Cancelled execution job: {}", jobId);
    }

    @Override @Transactional(readOnly = true)
    public Optional<ExecutionJob> getJobById(String jobId) { return executionRepository.findByJobId(jobId); }

    @Override @Transactional(readOnly = true)
    public List<ExecutionJob> getExecutionsByUser(int userId) { return executionRepository.findByUserId(userId); }

    @Override @Transactional(readOnly = true)
    public List<ExecutionJob> getExecutionsByProject(int projectId) { return executionRepository.findByProjectId(projectId); }

    @Override @Transactional(readOnly = true)
    public ExecutionJob getExecutionResult(String jobId) {
        return executionRepository.findByJobId(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Execution job not found: " + jobId));
    }

    @Override
    public List<String> getSupportedLanguages() {
        return List.of("Java", "Python", "JavaScript", "C++", "Go", "Rust");
    }

    @Override
    public String getLanguageVersion(String language) {
        Map<String, String> versions = new HashMap<>();
        versions.put("Java", "21"); versions.put("Python", "3.12");
        versions.put("JavaScript", "Node 20"); versions.put("C++", "GCC 13");
        versions.put("Go", "1.22"); versions.put("Rust", "1.77");
        return versions.getOrDefault(dockerService.normalizeDisplayLanguage(language), "Unknown");
    }

    @Override @Transactional(readOnly = true)
    public ExecutionStatsDto getExecutionStats(int userId) {
        long totalJobs  = executionRepository.countByUserId(userId);
        long successful = executionRepository.countByUserIdAndStatus(userId, "SUCCESS");
        long failed     = executionRepository.countByUserIdAndStatus(userId, "FAILED");
        long pending    = executionRepository.countByUserIdAndStatus(userId, "PENDING");
        long cancelled  = executionRepository.countByUserIdAndStatus(userId, "CANCELLED");
        UserCreditsDto wallet = walletService.getCredits(userId);
        log.info("Fetched execution stats for user: {}", userId);
        return new ExecutionStatsDto(
                totalJobs,
                successful,
                failed,
                pending,
                cancelled,
                wallet.getTotalRunsPurchased(),
                wallet.getRunsRemaining(),
                wallet.getTotalRunsUsed(),
                wallet.getCredits(),
                wallet.getRunsRemaining()
        );
    }

    private void applyQuotaPolicy(ExecutionJob executionJob) {
        String actorType = executionJob.getActorType() == null ? "" : executionJob.getActorType().trim().toUpperCase();
        if ("DEVELOPER".equals(actorType)) {
            if (executionJob.getUserId() == null) {
                throw new IllegalArgumentException("Developer executions require a user id.");
            }
            UserCreditWallet wallet = walletService.consumeRuns(executionJob.getUserId(), 1);
            applyWalletSnapshot(executionJob, walletService.toDto(wallet));
            return;
        }

        if ("GUEST".equals(actorType)) {
            if (executionJob.getGuestSessionId() == null || executionJob.getGuestSessionId().isBlank()) {
                throw new IllegalArgumentException("Guest executions require a guest session id.");
            }
            long used = executionRepository.countByGuestSessionId(executionJob.getGuestSessionId());
            if (used >= GUEST_RUN_LIMIT) {
                throw new ExecutionQuotaExceededException("Guest run limit reached. Buy credits to continue running public projects.");
            }
            executionJob.setQuotaLimit(GUEST_RUN_LIMIT);
            executionJob.setQuotaUsed((int) (used + 1));
            executionJob.setQuotaRemaining(Math.max(0, GUEST_RUN_LIMIT - (int) (used + 1)));
            executionJob.setUserId(null);
            return;
        }

        throw new IllegalArgumentException("Unsupported execution actor type.");
    }

    private void populateQuotaSnapshot(ExecutionJob executionJob) {
        if ("DEVELOPER".equalsIgnoreCase(executionJob.getActorType()) && executionJob.getUserId() != null) {
            UserCreditsDto wallet = walletService.getCredits(executionJob.getUserId());
            applyWalletSnapshot(executionJob, wallet);
            return;
        }

        if ("GUEST".equalsIgnoreCase(executionJob.getActorType()) && executionJob.getGuestSessionId() != null) {
            long used = executionRepository.countByGuestSessionId(executionJob.getGuestSessionId());
            executionJob.setQuotaLimit(GUEST_RUN_LIMIT);
            executionJob.setQuotaUsed((int) used);
            executionJob.setQuotaRemaining((int) Math.max(0, GUEST_RUN_LIMIT - used));
        }
    }

    private void applyWalletSnapshot(ExecutionJob executionJob, UserCreditsDto wallet) {
        executionJob.setQuotaLimit(wallet.getTotalRunsPurchased());
        executionJob.setQuotaUsed(wallet.getTotalRunsUsed());
        executionJob.setQuotaRemaining(wallet.getRunsRemaining());
        executionJob.setCredits(wallet.getCredits());
        executionJob.setRunsRemaining(wallet.getRunsRemaining());
        executionJob.setTotalRunsPurchased(wallet.getTotalRunsPurchased());
        executionJob.setTotalRunsUsed(wallet.getTotalRunsUsed());
    }

    private void applyCachedResult(ExecutionJob executionJob, CachedExecutionResult cachedResult) {
        long startedAt = System.currentTimeMillis();
        executionJob.setStatus(cachedResult.getStatus() != null ? cachedResult.getStatus() : "SUCCESS");
        executionJob.setStdout(cachedResult.getStdout() != null ? cachedResult.getStdout() : "");
        executionJob.setStderr(cachedResult.getStderr() != null ? cachedResult.getStderr() : "");
        executionJob.setExitCode(cachedResult.getExitCode());
        executionJob.setMemoryUsedKb(cachedResult.getMemoryUsedKb());
        executionJob.setErrorMessage(cachedResult.getErrorMessage());
        executionJob.setExecutionTimeMs(Math.max(1L, System.currentTimeMillis() - startedAt));
        executionJob.setCompletedAt(LocalDateTime.now());
        log.info("Execution cache hit for job {}", executionJob.getJobId());
    }
}
