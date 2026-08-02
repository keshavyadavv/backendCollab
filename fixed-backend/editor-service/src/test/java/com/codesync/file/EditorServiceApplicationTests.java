package com.codesync.file;

import com.codesync.file.entity.CodeFile;
import com.codesync.file.exception.ResourceNotFoundException;
import com.codesync.file.repository.FileRepository;
import com.codesync.file.service.impl.FileServiceImpl;
import com.codesync.file.client.PublicProjectClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EditorServiceApplicationTests {

    @Mock
    private FileRepository fileRepository;

    @Mock
    private PublicProjectClient publicProjectClient;

    @InjectMocks
    private FileServiceImpl fileService;

    @Test
    void createFileNormalizesPathAndDefaultsContent() {
        CodeFile file = CodeFile.builder()
                .projectId(1)
                .name("Main.java")
                .path("//src//Main.java")
                .createdById(9)
                .isDeleted(false)
                .build();

        when(fileRepository.findByProjectIdAndPathIgnoreCaseAndIsDeletedFalse(1, "src/Main.java"))
                .thenReturn(Optional.empty());
        when(fileRepository.findByProjectIdAndIsDeletedFalse(1)).thenReturn(List.of());
        when(fileRepository.save(any(CodeFile.class))).thenAnswer(invocation -> invocation.getArgument(0));

        fileService.createFile(file);

        ArgumentCaptor<CodeFile> captor = ArgumentCaptor.forClass(CodeFile.class);
        verify(fileRepository).save(captor.capture());
        assertThat(captor.getValue().getPath()).isEqualTo("src/Main.java");
        assertThat(captor.getValue().getContent()).isEqualTo("");
        assertThat(captor.getValue().getSize()).isZero();
    }

    @Test
    void createFileThrowsWhenPathAlreadyExists() {
        CodeFile file = CodeFile.builder()
                .projectId(1)
                .name("Main.java")
                .path("/src/Main.java")
                .build();

        CodeFile existing = CodeFile.builder()
                .fileId(100)
                .projectId(1)
                .path("src/Main.java")
                .build();

        when(fileRepository.findByProjectIdAndPathIgnoreCaseAndIsDeletedFalse(1, "src/Main.java"))
                .thenReturn(Optional.of(new CodeFile()));
        assertThatThrownBy(() -> fileService.createFile(file))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already exists");
    }

    @Test
    void getFileContentReturnsStoredContent() {
        CodeFile file = CodeFile.builder()
                .fileId(12)
                .content("System.out.println(\"hi\");")
                .build();
        when(fileRepository.findByFileIdAndIsDeletedFalse(12)).thenReturn(Optional.of(file));

        assertThat(fileService.getFileContent(12)).isEqualTo("System.out.println(\"hi\");");
    }

    @Test
    void getFileContentThrowsWhenMissing() {
        when(fileRepository.findByFileIdAndIsDeletedFalse(404)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> fileService.getFileContent(404))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateFileContentStoresContentEditorAndSize() {
        CodeFile file = CodeFile.builder()
                .fileId(12)
                .content("old")
                .build();
        when(fileRepository.findByFileIdAndIsDeletedFalse(12)).thenReturn(Optional.of(file));
        when(fileRepository.save(file)).thenReturn(file);

        fileService.updateFileContent(12, "new content", 44);

        assertThat(file.getContent()).isEqualTo("new content");
        assertThat(file.getLastEditedBy()).isEqualTo(44);
        assertThat(file.getSize()).isEqualTo(11L);
        verify(fileRepository).save(file);
    }

    @Test
    void deleteFileMarksFileAsDeleted() {
        CodeFile file = CodeFile.builder()
                .fileId(12)
                .isDeleted(false)
                .build();
        when(fileRepository.findByFileIdAndIsDeletedFalse(12)).thenReturn(Optional.of(file));

        fileService.deleteFile(12);

        assertThat(file.getIsDeleted()).isTrue();
        verify(fileRepository).save(file);
    }

    @Test
    void renameFolderAlsoUpdatesNestedChildPaths() {
        CodeFile folder = CodeFile.builder()
                .fileId(10)
                .projectId(1)
                .name("src")
                .path("src/")
                .language("folder")
                .isDeleted(false)
                .build();
        CodeFile childFile = CodeFile.builder()
                .fileId(11)
                .projectId(1)
                .name("App.java")
                .path("src/App.java")
                .language("java")
                .isDeleted(false)
                .build();
        CodeFile nestedFolder = CodeFile.builder()
                .fileId(12)
                .projectId(1)
                .name("utils")
                .path("src/utils/")
                .language("folder")
                .isDeleted(false)
                .build();

        when(fileRepository.findByFileIdAndIsDeletedFalse(10)).thenReturn(Optional.of(folder));
        when(fileRepository.findByProjectIdAndPathIgnoreCaseAndIsDeletedFalse(1, "src/server/")).thenReturn(Optional.empty());
        when(fileRepository.findByProjectIdAndIsDeletedFalse(1)).thenReturn(List.of(folder, childFile, nestedFolder));

        fileService.renameFile(10, "server");

        assertThat(folder.getName()).isEqualTo("server");
        assertThat(folder.getPath()).isEqualTo("src/server/");
        assertThat(childFile.getPath()).isEqualTo("src/server/App.java");
        assertThat(nestedFolder.getPath()).isEqualTo("src/server/utils/");
        verify(fileRepository).saveAll(List.of(folder, childFile, nestedFolder));
    }

    @Test
    void deleteFolderAlsoMarksNestedChildrenDeleted() {
        CodeFile folder = CodeFile.builder()
                .fileId(20)
                .projectId(1)
                .name("src")
                .path("src/")
                .language("folder")
                .isDeleted(false)
                .build();
        CodeFile childFile = CodeFile.builder()
                .fileId(21)
                .projectId(1)
                .name("App.java")
                .path("src/App.java")
                .language("java")
                .isDeleted(false)
                .build();
        CodeFile outsideFile = CodeFile.builder()
                .fileId(22)
                .projectId(1)
                .name("README.md")
                .path("README.md")
                .language("markdown")
                .isDeleted(false)
                .build();

        when(fileRepository.findByFileIdAndIsDeletedFalse(20)).thenReturn(Optional.of(folder));
        when(fileRepository.findByProjectIdAndIsDeletedFalse(1)).thenReturn(List.of(folder, childFile, outsideFile));

        fileService.deleteFile(20);

        assertThat(folder.getIsDeleted()).isTrue();
        assertThat(childFile.getIsDeleted()).isTrue();
        assertThat(outsideFile.getIsDeleted()).isFalse();
        verify(fileRepository).saveAll(List.of(folder, childFile, outsideFile));
    }

    @Test
    void searchInProjectMatchesNamePathOrContentIgnoringCase() {
        CodeFile nameMatch = CodeFile.builder().fileId(1).name("Main.java").path("src/Main.java").content("").build();
        CodeFile pathMatch = CodeFile.builder().fileId(2).name("Readme.md").path("docs/main-guide.md").content("").build();
        CodeFile contentMatch = CodeFile.builder().fileId(3).name("Notes.txt").path("notes.txt").content("contains MAIN idea").build();
        CodeFile noMatch = CodeFile.builder().fileId(4).name("Build.gradle").path("build.gradle").content("plugins").build();
        when(fileRepository.findByProjectIdAndIsDeletedFalse(1))
                .thenReturn(List.of(nameMatch, pathMatch, contentMatch, noMatch));

        assertThat(fileService.searchInProject(1, "main")).hasSize(3);
    }
}
