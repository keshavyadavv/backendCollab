package com.executionservice.service.impl;

import com.executionservice.dto.CachedExecutionResult;
import com.executionservice.entity.ExecutionJob;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.HexFormat;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ExecutionResultCacheService {

    private static final String CACHE_KEY_PREFIX = "execution:result:v2:";
    private static final Map<String, String> LANGUAGE_ALIASES = Map.ofEntries(
            Map.entry("java", "java"),
            Map.entry("python", "python"),
            Map.entry("py", "python"),
            Map.entry("javascript", "javascript"),
            Map.entry("js", "javascript"),
            Map.entry("node", "javascript"),
            Map.entry("nodejs", "javascript"),
            Map.entry("c++", "c++"),
            Map.entry("cpp", "c++"),
            Map.entry("cxx", "c++"),
            Map.entry("cc", "c++"),
            Map.entry("go", "go"),
            Map.entry("golang", "go"),
            Map.entry("rust", "rust"),
            Map.entry("rs", "rust")
    );
    private static final ExecutorService CACHE_WRITE_EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "execution-cache-writer");
        thread.setDaemon(true);
        return thread;
    });

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final Map<String, LocalCacheEntry> localCache = new ConcurrentHashMap<>();

    @Value("${execution.cache.enabled:true}")
    private boolean cacheEnabled;

    @Value("${execution.cache.ttl:PT24H}")
    private Duration cacheTtl;

    public Optional<CachedExecutionResult> get(ExecutionJob job) {
        if (!cacheEnabled) {
            return Optional.empty();
        }

        try {
            String cacheKey = buildCacheKey(job);
            CachedExecutionResult local = getLocal(cacheKey);
            if (local != null) {
                return Optional.of(local);
            }

            String payload = redisTemplate.opsForValue().get(cacheKey);
            if (payload == null || payload.isBlank()) {
                return Optional.empty();
            }
            CachedExecutionResult cached = objectMapper.readValue(payload, CachedExecutionResult.class);
            if (!"SUCCESS".equalsIgnoreCase(cached.getStatus())) {
                return Optional.empty();
            }
            localCache.put(cacheKey, new LocalCacheEntry(cached, Instant.now().plus(cacheTtl)));
            return Optional.of(cached);
        } catch (Exception cacheError) {
            log.warn("Execution cache lookup failed: {}", cacheError.getMessage());
            return Optional.empty();
        }
    }

    public void put(ExecutionJob job) {
        if (!cacheEnabled || !isCacheable(job)) {
            return;
        }

        CachedExecutionResult cached = CachedExecutionResult.builder()
                .language(job.getLanguage())
                .sourceCode(job.getSourceCode())
                .stdin(job.getStdin())
                .stdout(job.getStdout())
                .stderr(job.getStderr())
                .exitCode(job.getExitCode())
                .memoryUsedKb(job.getMemoryUsedKb())
                .status(job.getStatus())
                .errorMessage(job.getErrorMessage())
                .build();

        try {
            String cacheKey = buildCacheKey(job);
            localCache.put(cacheKey, new LocalCacheEntry(cached, Instant.now().plus(cacheTtl)));
            CACHE_WRITE_EXECUTOR.execute(() -> writeRedis(cacheKey, cached));
        } catch (Exception cacheError) {
            log.warn("Execution cache write failed: {}", cacheError.getMessage());
        }
    }

    private boolean isCacheable(ExecutionJob job) {
        return job != null
                && job.getLanguage() != null
                && job.getSourceCode() != null
                && "SUCCESS".equalsIgnoreCase(job.getStatus());
    }

    private String buildCacheKey(ExecutionJob job) throws JsonProcessingException {
        String normalizedPayload = objectMapper.writeValueAsString(CachedExecutionResult.builder()
                .language(normalizeLanguage(job.getLanguage()))
                .sourceCode(job.getSourceCode())
                .stdin(job.getStdin() == null ? "" : job.getStdin().replace("\r\n", "\n"))
                .build());

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(normalizedPayload.getBytes(StandardCharsets.UTF_8));
            return CACHE_KEY_PREFIX + HexFormat.of().formatHex(hashBytes);
        } catch (NoSuchAlgorithmException algorithmError) {
            throw new IllegalStateException("SHA-256 is not available", algorithmError);
        }
    }

    private CachedExecutionResult getLocal(String cacheKey) {
        LocalCacheEntry entry = localCache.get(cacheKey);
        if (entry == null) {
            return null;
        }
        if (entry.expiresAt().isBefore(Instant.now())) {
            localCache.remove(cacheKey);
            return null;
        }
        return entry.result();
    }

    private void writeRedis(String cacheKey, CachedExecutionResult cached) {
        try {
            redisTemplate.opsForValue().set(cacheKey, objectMapper.writeValueAsString(cached), cacheTtl);
        } catch (Exception cacheError) {
            log.warn("Execution cache write failed: {}", cacheError.getMessage());
        }
    }

    private String normalizeLanguage(String language) {
        if (language == null || language.isBlank()) {
            return "";
        }
        String normalized = LANGUAGE_ALIASES.get(language.trim().toLowerCase());
        return normalized != null ? normalized : language.trim().toLowerCase();
    }

    private record LocalCacheEntry(CachedExecutionResult result, Instant expiresAt) {
    }
}
