package com.executionservice;

import com.executionservice.dto.ExecutionResult;
import com.executionservice.entity.ExecutionJob;
import com.executionservice.service.impl.DockerService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@DisplayName("Docker runner integration tests")
class DockerServiceIntegrationTests {

    private static final DockerService dockerService = new DockerService();

    @BeforeAll
    static void requireDocker() throws IOException, InterruptedException {
        Process process = new ProcessBuilder("docker", "info").start();
        boolean finished = process.waitFor(10, TimeUnit.SECONDS);
        assumeTrue(finished && process.exitValue() == 0, "Docker must be available for integration tests");
    }

    @Test
    void runsPythonCode() {
        requireDockerImage("python:3.12-slim");
        assertExecution("py", "print(\"hello from python\")", "", "hello from python");
    }

    @Test
    void runsJavaScriptCode() {
        requireDockerImage("node:20-slim");
        assertExecution("js", "console.log(\"hello from node\")", "", "hello from node");
    }

    @Test
    void runsPackagedJavaCode() {
        requireDockerImage("eclipse-temurin:21-jdk-alpine");
        String source = """
                package demo;
                public class Runner {
                    public static void main(String[] args) {
                        System.out.println("hello from java");
                    }
                }
                """;
        assertExecution("java", source, "", "hello from java");
    }

    @Test
    void runsCppCode() {
        requireDockerImage("gcc:13");
        String source = """
                #include <iostream>
                int main() {
                    std::cout << "hello from cpp";
                    return 0;
                }
                """;
        assertExecution("cpp", source, "", "hello from cpp");
    }

    @Test
    void runsGoCode() {
        requireDockerImage("golang:1.22-alpine");
        String source = """
                package main
                import "fmt"
                func main() {
                    fmt.Println("hello from go")
                }
                """;
        assertExecution("golang", source, "", "hello from go");
    }

    @Test
    void runsRustCode() {
        requireDockerImage("rust:1.77-slim");
        assertExecution("rust", "fn main() { println!(\"hello from rust\"); }", "", "hello from rust");
    }

    private static void requireDockerImage(String image) {
        try {
            Process process = new ProcessBuilder("docker", "image", "inspect", image).start();
            boolean finished = process.waitFor(10, TimeUnit.SECONDS);
            assumeTrue(finished && process.exitValue() == 0, "Docker image must be available for integration test: " + image);
        } catch (IOException | InterruptedException ex) {
            assumeTrue(false, "Unable to verify Docker image availability: " + image);
        }
    }

    private void assertExecution(String language, String sourceCode, String stdin, String expectedOutput) {
        ExecutionJob job = ExecutionJob.builder()
                .jobId(UUID.randomUUID().toString())
                .language(language)
                .sourceCode(sourceCode)
                .stdin(stdin)
                .build();

        ExecutionResult result = dockerService.runCode(job);

        assertThat(result.isSuccess())
                .withFailMessage("Language %s failed. exitCode=%s stdout=%s stderr=%s",
                        language, result.getExitCode(), result.getStdout(), result.getStderr())
                .isTrue();
        assertThat(result.getExitCode()).isZero();
        assertThat(result.getStdout()).contains(expectedOutput);
        assertThat(result.getStderr()).isBlank();
    }
}
