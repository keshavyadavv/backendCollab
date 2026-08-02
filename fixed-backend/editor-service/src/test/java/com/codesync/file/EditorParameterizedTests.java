package com.codesync.file;

import com.codesync.file.util.PathUtil;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class EditorParameterizedTests {

    @ParameterizedTest(name = "normalize path case {index}")
    @MethodSource("normalizeCases")
    void normalizePathHandlesSlashCleanup(String rawPath, String expected) {
        assertThat(PathUtil.normalizePath(rawPath)).isEqualTo(expected);
    }

    @ParameterizedTest(name = "folder path case {index}")
    @MethodSource("folderIndexes")
    void buildFolderPathAlwaysEndsWithSlash(int index) {
        String path = PathUtil.buildFolderPath("src/module" + index, "folder" + index);

        assertThat(path).isEqualTo("src/module" + index + "/folder" + index + "/");
        assertThat(path).endsWith("/");
    }

    @ParameterizedTest(name = "file path case {index}")
    @MethodSource("fileIndexes")
    void buildFilePathAppendsFileName(int index) {
        String path = PathUtil.buildFilePath("src/module" + index, "Main" + index + ".java");

        assertThat(path).isEqualTo("src/module" + index + "/Main" + index + ".java");
        assertThat(PathUtil.getParentPath(path)).isEqualTo("src/module" + index);
    }

    static Stream<org.junit.jupiter.params.provider.Arguments> normalizeCases() {
        return Stream.of(
                org.junit.jupiter.params.provider.Arguments.of(null, ""),
                org.junit.jupiter.params.provider.Arguments.of("", ""),
                org.junit.jupiter.params.provider.Arguments.of("   ", ""),
                org.junit.jupiter.params.provider.Arguments.of("/src/Main.java", "src/Main.java"),
                org.junit.jupiter.params.provider.Arguments.of("//src//Main.java", "src/Main.java"),
                org.junit.jupiter.params.provider.Arguments.of("src\\\\Main.java", "src/Main.java"),
                org.junit.jupiter.params.provider.Arguments.of(" /src//nested\\\\file.js ", "src/nested/file.js"),
                org.junit.jupiter.params.provider.Arguments.of("folder/", "folder/"),
                org.junit.jupiter.params.provider.Arguments.of("one//two//three", "one/two/three"),
                org.junit.jupiter.params.provider.Arguments.of("/one/two", "one/two"),
                org.junit.jupiter.params.provider.Arguments.of("one\\two\\three", "one/two/three"),
                org.junit.jupiter.params.provider.Arguments.of("a//b//c//", "a/b/c/"),
                org.junit.jupiter.params.provider.Arguments.of("docs/readme.md", "docs/readme.md"),
                org.junit.jupiter.params.provider.Arguments.of("src////test////App.java", "src/test/App.java"),
                org.junit.jupiter.params.provider.Arguments.of("alpha", "alpha"),
                org.junit.jupiter.params.provider.Arguments.of("/alpha", "alpha"),
                org.junit.jupiter.params.provider.Arguments.of("alpha/beta", "alpha/beta"),
                org.junit.jupiter.params.provider.Arguments.of("alpha\\\\beta", "alpha/beta"),
                org.junit.jupiter.params.provider.Arguments.of("alpha//beta//gamma", "alpha/beta/gamma"),
                org.junit.jupiter.params.provider.Arguments.of("/alpha//beta\\\\gamma", "alpha/beta/gamma")
        );
    }

    static Stream<Integer> folderIndexes() {
        return IntStream.rangeClosed(1, 12).boxed();
    }

    static Stream<Integer> fileIndexes() {
        return IntStream.rangeClosed(1, 11).boxed();
    }
}
