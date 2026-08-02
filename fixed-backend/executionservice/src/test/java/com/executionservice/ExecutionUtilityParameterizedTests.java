package com.executionservice;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.executionservice.dto.ExecutionRequestDto;
import com.executionservice.entity.ExecutionJob;
import com.executionservice.mapper.ExecutionMapper;
import com.executionservice.service.impl.DockerService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class ExecutionUtilityParameterizedTests {

    private final DockerService dockerService = new DockerService();

    @ParameterizedTest(name = "docker metadata case {index}: {0}")
    @CsvSource({
            "java,eclipse-temurin:21-jdk-alpine,Main.java",
            "python,python:3.12-slim,main.py",
            "javascript,node:20-slim,main.js",
            "c++,gcc:13,main.cpp",
            "go,golang:1.22-alpine,main.go",
            "rust,rust:1.77-slim,main.rs"
    })
    void dockerServiceReturnsExpectedImageAndSourceFile(String language, String image, String fileName) {
        String dockerImage = ReflectionTestUtils.invokeMethod(dockerService, "getDockerImage", language);
        String sourceFileName = ReflectionTestUtils.invokeMethod(dockerService, "getSourceFileName", language);

        assertThat(dockerImage).isEqualTo(image);
        assertThat(sourceFileName).isEqualTo(fileName);
    }

    @ParameterizedTest(name = "language alias case {index}: {0}")
    @CsvSource({
            "Java,Java",
            "java,Java",
            "py,Python",
            "Python,Python",
            "js,JavaScript",
            "node,JavaScript",
            "cpp,C++",
            "c++,C++",
            "golang,Go",
            "rs,Rust"
    })
    void dockerServiceNormalizesLanguageAliases(String input, String expectedDisplayName) {
        String displayName = dockerService.normalizeDisplayLanguage(input);

        assertThat(displayName).isEqualTo(expectedDisplayName);
    }

    @ParameterizedTest(name = "class extraction case {index}")
    @MethodSource("javaSources")
    void dockerServiceExtractsJavaClassName(String sourceCode, String expectedClass) {
        String className = ReflectionTestUtils.invokeMethod(dockerService, "extractClassName", sourceCode);

        assertThat(className).isEqualTo(expectedClass);
    }

    @ParameterizedTest(name = "java main class case {index}")
    @MethodSource("javaMainSources")
    void dockerServiceExtractsJavaMainClassName(String sourceCode, String expectedClass) {
        String className = ReflectionTestUtils.invokeMethod(dockerService, "extractMainClassName", sourceCode);

        assertThat(className).isEqualTo(expectedClass);
    }

    @ParameterizedTest(name = "java package case {index}")
    @CsvSource(value = {
            "'package demo;\\npublic class Main {}',demo",
            "'package com.codesync.exec;\\nclass Runner {}',com.codesync.exec",
            "'public class Main {}',''"
    })
    void dockerServiceExtractsJavaPackageName(String sourceCode, String expectedPackage) {
        String packageName = ReflectionTestUtils.invokeMethod(dockerService, "extractPackageName", sourceCode.replace("\\n", System.lineSeparator()));

        assertThat(packageName).isEqualTo(expectedPackage);
    }

    @ParameterizedTest(name = "execution mapper case {index}")
    @MethodSource("requestIndexes")
    void executionMapperCopiesRequestFields(int index) {
        ExecutionRequestDto dto = new ExecutionRequestDto();
        dto.setProjectId(index);
        dto.setFileId(index * 10);
        dto.setUserId(index * 100);
        dto.setLanguage(index % 2 == 0 ? "Java" : "Python");
        dto.setSourceCode("code-" + index);
        dto.setStdin("input-" + index);

        ExecutionJob job = ExecutionMapper.toEntity(dto);

        assertThat(job.getProjectId()).isEqualTo(index);
        assertThat(job.getFileId()).isEqualTo(index * 10);
        assertThat(job.getUserId()).isEqualTo(index * 100);
        assertThat(job.getLanguage()).isEqualTo(dto.getLanguage());
        assertThat(job.getSourceCode()).isEqualTo("code-" + index);
        assertThat(job.getStdin()).isEqualTo("input-" + index);
    }

    @Test
    void executionRequestDtoAcceptsInputAliasForStdin() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        String payload = """
                {
                  "projectId": 10,
                  "fileId": 20,
                  "userId": 30,
                  "language": "Python",
                  "sourceCode": "print(input())",
                  "input": "hello from user"
                }
                """;

        ExecutionRequestDto dto = objectMapper.readValue(payload, ExecutionRequestDto.class);

        assertThat(dto.getStdin()).isEqualTo("hello from user");
    }

    static Stream<org.junit.jupiter.params.provider.Arguments> javaSources() {
        return Stream.of(
                org.junit.jupiter.params.provider.Arguments.of("public class Main { public static void main(String[] args) {} }", "Main"),
                org.junit.jupiter.params.provider.Arguments.of("class App { }", "App"),
                org.junit.jupiter.params.provider.Arguments.of(" public final class Sample { }", "Sample"),
                org.junit.jupiter.params.provider.Arguments.of("abstract class Worker {}", "Worker"),
                org.junit.jupiter.params.provider.Arguments.of("package demo;\npublic class Runner {}", "Runner"),
                org.junit.jupiter.params.provider.Arguments.of("public class AlphaBeta {}", "AlphaBeta"),
                org.junit.jupiter.params.provider.Arguments.of("public   class  Trimmed {}", "Trimmed"),
                org.junit.jupiter.params.provider.Arguments.of("", "Main"),
                org.junit.jupiter.params.provider.Arguments.of((String) null, "Main"),
                org.junit.jupiter.params.provider.Arguments.of("// no class here", "Main")
        );
    }

    static Stream<Integer> requestIndexes() {
        return IntStream.rangeClosed(1, 24).boxed();
    }

    static Stream<org.junit.jupiter.params.provider.Arguments> javaMainSources() {
        return Stream.of(
                org.junit.jupiter.params.provider.Arguments.of(
                        "public class Main { public static void main(String[] args) {} }",
                        "Main"
                ),
                org.junit.jupiter.params.provider.Arguments.of(
                        "package demo;\npublic class Runner { public static void main(String[] args) {} }",
                        "Runner"
                ),
                org.junit.jupiter.params.provider.Arguments.of(
                        "package demo; public class Runner { public static void main(String[] args) {} }",
                        "Runner"
                ),
                org.junit.jupiter.params.provider.Arguments.of(
                        "class Helper {}\npublic class App { public static void main(String[] args) {} }",
                        "App"
                ),
                org.junit.jupiter.params.provider.Arguments.of(
                        "class Helper {}",
                        "Helper"
                )
        );
    }
}
