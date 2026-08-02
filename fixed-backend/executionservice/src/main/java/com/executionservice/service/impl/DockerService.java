package com.executionservice.service.impl;

import com.executionservice.dto.ExecutionResult;
import com.executionservice.entity.ExecutionJob;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
public class DockerService {

    private static final long DEFAULT_TIMEOUT_SECONDS = 15;
    private static final long DOCKER_HEALTHCHECK_CACHE_MS = 300_000;
    private static final long EXECUTION_TIMEOUT_BUFFER_SECONDS = 1;
    private static final String DOCKER_CPU_LIMIT = "1.0";
    private static final String DOCKER_MEMORY_LIMIT = "512m";
    private static final String DOCKER_MEMORY_SWAP_LIMIT = "512m";
    private static final String WORKSPACE = "/workspace";
    private static final String RUNNER_CONTAINER_PREFIX = "codesync_runner_";
    private static final String RUNNER_JOB_ROOT = "/tmp/codesync_jobs";
    private static final long RUNNER_START_TIMEOUT_SECONDS = 30;
    private static final long FILE_COPY_TIMEOUT_SECONDS = 10;
    private static final String WINDOWS_DOCKER_CLI = "C:\\Program Files\\Docker\\Docker\\resources\\bin\\docker.exe";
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
    private static final Map<String, String> DISPLAY_NAMES = Map.of(
            "java", "Java",
            "python", "Python",
            "javascript", "JavaScript",
            "c++", "C++",
            "go", "Go",
            "rust", "Rust"
    );
    private final Set<String> verifiedImages = ConcurrentHashMap.newKeySet();
    private final Map<String, Object> runnerLocks = new ConcurrentHashMap<>();
    private volatile long lastDockerHealthcheckAt = 0L;

    @PostConstruct
    void preWarmPopularRunners() {
        Thread preWarmThread = new Thread(() -> {
            try {
                ensureDockerAvailable();
                for (String language : List.of("java", "python", "javascript")) {
                    String image = getDockerImage(language);
                    try {
                        ensureImageAvailable(image);
                        ensureWarmRunnerAvailable(buildRunnerName(language), image);
                    } catch (Exception imageOrRunnerError) {
                        log.debug("Skipping pre-warm for {}: {}", language, imageOrRunnerError.getMessage());
                    }
                }
            } catch (Exception dockerError) {
                log.debug("Skipping runner pre-warm because Docker is unavailable: {}", dockerError.getMessage());
            }
        }, "codesync-runner-prewarm");
        preWarmThread.setDaemon(true);
        preWarmThread.start();
    }

    public ExecutionResult runCode(ExecutionJob job) {
        Path tempDir = null;
        String containerName = "exec_" + sanitizeJobId(job.getJobId()).substring(0, 12);

        try {
            String normalizedLanguage = normalizeLanguage(job.getLanguage());
            long timeoutSeconds = getTimeoutSeconds(normalizedLanguage);
            ensureDockerAvailable();

            tempDir = Files.createTempDirectory("sandbox_" + job.getJobId());

            // Write source code file
            String filename = getSourceFileName(normalizedLanguage);
            Path sourcePath = tempDir.resolve(filename);
            Files.writeString(sourcePath, job.getSourceCode());

            // Write stdin file (always create it so the script can redirect from it)
            String stdinContent = (job.getStdin() != null && !job.getStdin().isBlank())
                    ? job.getStdin() : "";
            Files.writeString(tempDir.resolve("input.txt"), stdinContent);

            String image = getDockerImage(normalizedLanguage);
            ensureImageAvailable(image);

            try {
                return runUsingWarmRunner(job, normalizedLanguage, timeoutSeconds, tempDir, image);
            } catch (Exception warmRunnerError) {
                log.warn("Warm runner failed for job {} and language {}. Falling back to one-off container. {}",
                        job.getJobId(), normalizedLanguage, warmRunnerError.getMessage());
                return runUsingEphemeralContainer(job, normalizedLanguage, timeoutSeconds, tempDir, containerName, image);
            }

        } catch (Exception e) {
            log.error("Execution failed for job {}", job.getJobId(), e);
            return ExecutionResult.builder()
                    .success(false)
                    .stdout("")
                    .stderr(e.getMessage())
                    .exitCode(-1)
                    .errorMessage(e.getMessage())
                    .build();
        } finally {
            if (tempDir != null) deleteDirectory(tempDir);
        }
    }

    private ExecutionResult runUsingWarmRunner(
            ExecutionJob job,
            String normalizedLanguage,
            long timeoutSeconds,
            Path tempDir,
            String image
    ) throws Exception {
        String runnerName = buildRunnerName(normalizedLanguage);
        String jobDir = RUNNER_JOB_ROOT + "/" + sanitizeJobId(job.getJobId());
        String sourceFilename = getSourceFileName(normalizedLanguage);

        ensureWarmRunnerAvailable(runnerName, image);

        runProcessOrThrow(
                List.of("docker", "exec", runnerName, "sh", "-c", "mkdir -p " + RUNNER_JOB_ROOT + " " + jobDir),
                FILE_COPY_TIMEOUT_SECONDS,
                "Failed to create runner workspace"
        );

        writeFileToContainer(runnerName, jobDir + "/" + sourceFilename, Files.readAllBytes(tempDir.resolve(sourceFilename)));
        writeFileToContainer(runnerName, jobDir + "/input.txt", Files.readAllBytes(tempDir.resolve("input.txt")));

        String runScript = buildRunScript(normalizedLanguage, job.getSourceCode(), jobDir);
        List<String> command = List.of(
                "docker", "exec",
                "--workdir", jobDir,
                runnerName,
                "sh", "-c",
                appendInputRedirect(runScript, job.getStdin(), jobDir + "/input.txt")
        );

        try {
            ProcessResult processResult = runProcess(command, timeoutSeconds);
            if (!processResult.finished()) {
                resetRunner(runnerName);
            }
            return toExecutionResult(job.getJobId(), processResult, timeoutSeconds);
        } finally {
            cleanupRunnerWorkspace(runnerName, jobDir);
        }
    }

    private ExecutionResult runUsingEphemeralContainer(
            ExecutionJob job,
            String normalizedLanguage,
            long timeoutSeconds,
            Path tempDir,
            String containerName,
            String image
    ) throws Exception {
        String runScript = buildRunScript(normalizedLanguage, job.getSourceCode(), WORKSPACE);
        List<String> command = Arrays.asList(
                "docker", "run", "--rm",
                "--name", containerName,
                "--network", "none",
                "--cpus", DOCKER_CPU_LIMIT,
                "--memory", DOCKER_MEMORY_LIMIT,
                "--memory-swap", DOCKER_MEMORY_SWAP_LIMIT,
                "-v", tempDir.toAbsolutePath() + ":" + WORKSPACE + ":ro",
                "--workdir", WORKSPACE,
                image,
                "sh", "-c", runScript + " < " + WORKSPACE + "/input.txt"
        );
        command.set(command.size() - 1, appendInputRedirect(runScript, job.getStdin(), WORKSPACE + "/input.txt"));

        ProcessResult processResult = runProcess(command, timeoutSeconds);
        if (!processResult.finished()) {
            killContainer(containerName);
        }
        return toExecutionResult(job.getJobId(), processResult, timeoutSeconds);
    }

    /**
     * Builds the inline shell script to compile + run code for each language.
     * This removes the need for an external /run_code.sh baked into the image.
     */
 // Updated buildRunScript - Now takes sourceCode as parameter (No 'job' dependency)
    private String buildRunScript(String language, String sourceCode, String workspaceDir) {
        return switch (normalizeLanguage(language)) {
            case "python" -> "python " + workspaceDir + "/main.py";

            case "javascript" -> "node " + workspaceDir + "/main.js";

            case "java" -> buildJavaCommand(sourceCode, workspaceDir);   // Pass sourceCode here

            case "c++" -> "cd /tmp && cp " + workspaceDir + "/main.cpp . && g++ -o main main.cpp && ./main";

            case "go" -> "mkdir -p /tmp/gocache /tmp/gomod && cd /tmp && cp " + workspaceDir +
                    "/main.go . && env GO111MODULE=off GOCACHE=/tmp/gocache GOMODCACHE=/tmp/gomod HOME=/tmp go run main.go";

            case "rust" -> "cd /tmp && cp " + workspaceDir + "/main.rs . && rustc -o main main.rs && ./main";

            default -> throw new IllegalArgumentException("Unsupported language: " + language);
        };
    }
    
    //extract the public class name of the class which contains main method
 // Add this method in your DockerService class
    private String extractClassName(String sourceCode) {
        if (sourceCode == null || sourceCode.trim().isEmpty()) {
            return "Main";
        }
        String sanitizedSource = stripComments(sourceCode);

        // Improved regex to find class name (handles public class, class, extra spaces)
        Pattern pattern = Pattern.compile(
            "(?:public\\s+)?(?:final\\s+|abstract\\s+)?class\\s+(\\w+)",
            Pattern.CASE_INSENSITIVE
        );

        Matcher matcher = pattern.matcher(sanitizedSource);
        if (matcher.find()) {
            return matcher.group(1);
        }

        return "Main"; // fallback
    }
    
    private String extractPackageName(String sourceCode) {
        if (sourceCode == null || sourceCode.isBlank()) {
            return "";
        }

        Matcher matcher = Pattern.compile("(?m)^\\s*package\\s+([\\w.]+)\\s*;").matcher(stripComments(sourceCode));
        return matcher.find() ? matcher.group(1) : "";
    }

    private String extractMainClassName(String sourceCode) {
        if (sourceCode == null || sourceCode.isBlank()) {
            return "Main";
        }
        String sanitizedSource = stripComments(sourceCode);

        Pattern classPattern = Pattern.compile(
                "(?:public\\s+)?(?:final\\s+|abstract\\s+)?class\\s+(\\w+)\\b",
                Pattern.CASE_INSENSITIVE
        );
        Matcher matcher = classPattern.matcher(sanitizedSource);
        List<MatchResult> classes = new ArrayList<>();
        while (matcher.find()) {
            classes.add(matcher.toMatchResult());
        }

        Pattern mainPattern = Pattern.compile("public\\s+static\\s+void\\s+main\\s*\\(", Pattern.CASE_INSENSITIVE);
        for (int index = 0; index < classes.size(); index++) {
            MatchResult result = classes.get(index);
            int segmentStart = result.end();
            int segmentEnd = index + 1 < classes.size() ? classes.get(index + 1).start() : sanitizedSource.length();
            String classBody = sanitizedSource.substring(segmentStart, segmentEnd);
            if (mainPattern.matcher(classBody).find()) {
                return result.group(1);
            }
        }
        return extractClassName(sourceCode);
    }

    private String stripComments(String sourceCode) {
        return sourceCode
                .replaceAll("(?s)/\\*.*?\\*/", " ")
                .replaceAll("(?m)//.*$", " ");
    }

    private String buildJavaCommand(String sourceCode, String workspaceDir) {
        String className = extractMainClassName(sourceCode);
        String packageName = extractPackageName(sourceCode);
        String fullyQualifiedClassName = packageName.isBlank() ? className : packageName + "." + className;

        return "mkdir -p /tmp/src /tmp/out && " +
               "cp " + workspaceDir + "/Main.java /tmp/src/" + className + ".java && " +
               "cd /tmp/src && " +
               "javac -encoding UTF-8 -d /tmp/out " + className + ".java && " +
               "java -cp /tmp/out " + fullyQualifiedClassName;
    }

    private void ensureWarmRunnerAvailable(String runnerName, String image) throws IOException, InterruptedException {
        Object lock = runnerLocks.computeIfAbsent(runnerName, ignored -> new Object());
        synchronized (lock) {
            if (isContainerRunning(runnerName)) {
                return;
            }

            if (containerExists(runnerName)) {
                killContainer(runnerName);
            }

            List<String> command = List.of(
                    "docker", "run", "-d",
                    "--name", runnerName,
                    "--network", "none",
                    "--cpus", DOCKER_CPU_LIMIT,
                    "--memory", DOCKER_MEMORY_LIMIT,
                    "--memory-swap", DOCKER_MEMORY_SWAP_LIMIT,
                    image,
                    "sh", "-c", "while true; do sleep 3600; done"
            );

            runProcessOrThrow(command, RUNNER_START_TIMEOUT_SECONDS,
                    "Failed to start warm runner container for " + runnerName);
        }
    }

    private boolean isContainerRunning(String containerName) throws IOException, InterruptedException {
        Process process = new ProcessBuilder(resolveDockerExecutable(
                List.of("docker", "inspect", "-f", "{{.State.Running}}", containerName)
        )).start();
        boolean finished = process.waitFor(5, TimeUnit.SECONDS);
        if (!finished || process.exitValue() != 0) {
            return false;
        }
        return "true".equalsIgnoreCase(readStream(process.getInputStream()).trim());
    }

    private boolean containerExists(String containerName) throws IOException, InterruptedException {
        Process process = new ProcessBuilder(resolveDockerExecutable(
                List.of("docker", "inspect", containerName)
        )).start();
        boolean finished = process.waitFor(5, TimeUnit.SECONDS);
        return finished && process.exitValue() == 0;
    }

    private void resetRunner(String runnerName) {
        try {
            killContainer(runnerName);
        } catch (Exception ignored) {
            // Best effort cleanup. Runner will be re-created on next run.
        }
    }

    private void cleanupRunnerWorkspace(String runnerName, String jobDir) {
        try {
            runProcess(
                    List.of("docker", "exec", runnerName, "sh", "-c",
                            "rm -rf " + jobDir + " /tmp/src /tmp/out /tmp/main /tmp/gocache /tmp/gomod"),
                    3
            );
        } catch (Exception ignored) {
            // Best effort cleanup.
        }
    }

    private void writeFileToContainer(String runnerName, String containerPath, byte[] content)
            throws IOException, InterruptedException {
        Process process = new ProcessBuilder(resolveDockerExecutable(
                List.of("docker", "exec", "-i", runnerName, "sh", "-c", "cat > " + containerPath)
        )).start();

        try (OutputStream output = process.getOutputStream()) {
            output.write(content);
        }

        boolean finished = process.waitFor(FILE_COPY_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        if (!finished || process.exitValue() != 0) {
            process.destroyForcibly();
            String error = readStream(process.getErrorStream());
            throw new IllegalStateException("Failed to write execution file in runner. " + error.trim());
        }
    }

    private ProcessResult runProcess(List<String> command, long timeoutSeconds) throws IOException, InterruptedException {
        long start = System.currentTimeMillis();
        ProcessBuilder pb = new ProcessBuilder(resolveDockerExecutable(command));
        pb.redirectErrorStream(false);
        Process process = pb.start();
        process.getOutputStream().close();

        StringBuilder stdoutBuffer = new StringBuilder();
        StringBuilder stderrBuffer = new StringBuilder();

        Thread stdoutThread = new Thread(() -> readLines(process.getInputStream(), stdoutBuffer));
        Thread stderrThread = new Thread(() -> readLines(process.getErrorStream(), stderrBuffer));
        stdoutThread.start();
        stderrThread.start();

        boolean finished = process.waitFor(timeoutSeconds + EXECUTION_TIMEOUT_BUFFER_SECONDS, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
        }

        stdoutThread.join(2000);
        stderrThread.join(2000);

        long end = System.currentTimeMillis();
        int exitCode = finished ? process.exitValue() : -1;

        return new ProcessResult(
                finished,
                exitCode,
                stdoutBuffer.toString().trim(),
                stderrBuffer.toString().trim(),
                end - start
        );
    }

    private void runProcessOrThrow(List<String> command, long timeoutSeconds, String failureMessage)
            throws IOException, InterruptedException {
        ProcessResult result = runProcess(command, timeoutSeconds);
        if (!result.finished() || result.exitCode() != 0) {
            throw new IllegalStateException(failureMessage + ". " + result.stderr());
        }
    }

    private ExecutionResult toExecutionResult(String jobId, ProcessResult processResult, long timeoutSeconds) {
        log.info("Job {} finished: exitCode={} timeMs={}", jobId, processResult.exitCode(), processResult.executionTimeMs());
        return ExecutionResult.builder()
                .success(processResult.exitCode() == 0)
                .stdout(processResult.stdout())
                .stderr(processResult.stderr())
                .exitCode(processResult.exitCode())
                .executionTimeMs(processResult.executionTimeMs())
                .errorMessage(buildErrorMessage(
                        processResult.finished(),
                        processResult.exitCode(),
                        processResult.stderr(),
                        timeoutSeconds
                ))
                .build();
    }

    private void readLines(InputStream inputStream, StringBuilder target) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                target.append(line).append("\n");
            }
        } catch (IOException ignored) {
        }
    }

    private List<String> resolveDockerExecutable(List<String> command) {
        if (command == null || command.isEmpty()) {
            return command;
        }
        if (!"docker".equalsIgnoreCase(command.get(0))) {
            return command;
        }
        String osName = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!osName.contains("win")) {
            return command;
        }
        List<String> resolved = new ArrayList<>(command);
        Path dockerCli = Paths.get(WINDOWS_DOCKER_CLI);
        if (Files.exists(dockerCli)) {
            resolved.set(0, dockerCli.toString());
        }
        return resolved;
    }

    private String appendInputRedirect(String runScript, String stdin, String inputFile) {
        if (stdin == null || stdin.isBlank()) {
            return runScript;
        }
        return runScript + " < " + inputFile;
    }

    private String buildRunnerName(String normalizedLanguage) {
        return RUNNER_CONTAINER_PREFIX + normalizedLanguage.replaceAll("[^a-z0-9]", "_");
    }

    private String sanitizeJobId(String jobId) {
        String value = (jobId == null || jobId.isBlank())
                ? UUID.randomUUID().toString()
                : jobId;
        String sanitized = value.replaceAll("[^A-Za-z0-9_-]", "");
        if (sanitized.length() < 12) {
            sanitized = String.format("%1$-" + 12 + "s", sanitized).replace(' ', '0');
        }
        return sanitized;
    }

    private record ProcessResult(
            boolean finished,
            int exitCode,
            String stdout,
            String stderr,
            long executionTimeMs
    ) {
    }

    private String getDockerImage(String language) {
        return switch (normalizeLanguage(language)) {
            case "java"       -> "eclipse-temurin:21-jdk-alpine";
            case "python"     -> "python:3.12-slim";
            case "javascript" -> "node:20-slim";
            case "c++"        -> "gcc:13";
            case "go"         -> "golang:1.22-alpine";
            case "rust"       -> "rust:1.77-slim";
            default -> throw new IllegalArgumentException("Unsupported language: " + language);
        };
    }

    private String getSourceFileName(String language) {
        return switch (normalizeLanguage(language)) {
            case "java"       -> "Main.java";
            case "python"     -> "main.py";
            case "javascript" -> "main.js";
            case "c++"        -> "main.cpp";
            case "go"         -> "main.go";
            case "rust"       -> "main.rs";
            default -> "code.txt";
        };
    }

    public String normalizeDisplayLanguage(String language) {
        return DISPLAY_NAMES.get(normalizeLanguage(language));
    }

    private String normalizeLanguage(String language) {
        if (language == null || language.isBlank()) {
            throw new IllegalArgumentException("Language is required");
        }

        String normalized = LANGUAGE_ALIASES.get(language.trim().toLowerCase(Locale.ROOT));
        if (normalized == null) {
            throw new IllegalArgumentException("Unsupported language: " + language);
        }
        return normalized;
    }

    private void ensureDockerAvailable() throws IOException, InterruptedException {
        long now = System.currentTimeMillis();
        if (now - lastDockerHealthcheckAt < DOCKER_HEALTHCHECK_CACHE_MS) {
            return;
        }

        synchronized (this) {
            now = System.currentTimeMillis();
            if (now - lastDockerHealthcheckAt < DOCKER_HEALTHCHECK_CACHE_MS) {
                return;
            }

            Process process = new ProcessBuilder(resolveDockerExecutable(
                    List.of("docker", "version", "--format", "{{.Server.Version}}")
            )).start();
            boolean finished = process.waitFor(15, TimeUnit.SECONDS);
            if (!finished || process.exitValue() != 0) {
                String error = finished ? readStream(process.getErrorStream()) : "Docker did not respond in time";
                throw new IllegalStateException("Docker daemon is not available. Start Docker Desktop and try again. " + error.trim());
            }

            lastDockerHealthcheckAt = System.currentTimeMillis();
        }
    }

    private void ensureImageAvailable(String image) throws IOException, InterruptedException {
        if (verifiedImages.contains(image)) {
            return;
        }

        Process process = new ProcessBuilder(resolveDockerExecutable(
                List.of("docker", "image", "inspect", image)
        )).start();
        boolean finished = process.waitFor(10, TimeUnit.SECONDS);
        if (!finished || process.exitValue() != 0) {
            throw new IllegalStateException("Missing Docker image " + image + ". Pull it first before running code.");
        }
        verifiedImages.add(image);
    }

    private long getTimeoutSeconds(String language) {
        return switch (normalizeLanguage(language)) {
            case "go" -> 60;
            case "java", "rust", "c++" -> 30;
            default -> DEFAULT_TIMEOUT_SECONDS;
        };
    }

    private String buildErrorMessage(boolean finished, int exitCode, String stderr, long timeoutSeconds) {
        if (!finished) {
            return "Execution timed out after " + timeoutSeconds + "s";
        }
        if (exitCode == 0) {
            return null;
        }
        if (stderr == null || stderr.isBlank()) {
            return "Execution failed with exit code " + exitCode;
        }
        return stderr;
    }

    private String readStream(InputStream stream) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream))) {
            StringBuilder text = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                if (!text.isEmpty()) {
                    text.append(System.lineSeparator());
                }
                text.append(line);
            }
            return text.toString();
        }
    }

    public void killContainer(String containerIdOrName) {
        try {
            new ProcessBuilder(resolveDockerExecutable(
                    List.of("docker", "kill", containerIdOrName)
            )).start().waitFor(3, TimeUnit.SECONDS);
            new ProcessBuilder(resolveDockerExecutable(
                    List.of("docker", "rm", "-f", containerIdOrName)
            )).start().waitFor(3, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("Failed to kill container {}: {}", containerIdOrName, e.getMessage());
        }
    }

    private void deleteDirectory(Path path) {
        try {
            Files.walk(path)
                    .sorted(Comparator.reverseOrder())
                    .forEach(p -> {
                        try { Files.delete(p); } catch (IOException ignored) {}
                    });
        } catch (IOException ignored) {}
    }
}
