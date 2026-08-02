package com.codesync.file.service.impl;


import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import com.codesync.file.client.PublicProjectClient;
import com.codesync.file.dto.CodeFileResponse;
import com.codesync.file.entity.CodeFile;
import com.codesync.file.exception.ResourceNotFoundException;
import com.codesync.file.mapper.CodeFileMapper;
import com.codesync.file.repository.FileRepository;
import com.codesync.file.service.FileService;
import com.codesync.file.util.PathUtil;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FileServiceImpl implements FileService {

    private final FileRepository fileRepository;
    private final PublicProjectClient publicProjectClient;

    @Override
    public CodeFileResponse createFile(CodeFile codeFile) {
        String normalizedPath = PathUtil.normalizePath(codeFile.getPath());
        if (normalizedPath.endsWith("/")) {
            throw new IllegalArgumentException("File path cannot end with '/'");
        }

        assertPathAvailable(codeFile.getProjectId(), normalizedPath, null, "File");

        codeFile.setPath(normalizedPath);
        if (codeFile.getContent() == null) {
            codeFile.setContent("");
        }
        codeFile.setSize((long) codeFile.getContent().getBytes().length);

        CodeFile saved = fileRepository.save(codeFile);
        return CodeFileMapper.toResponse(saved);
    }

    @Override
    public CodeFileResponse getFileById(Integer fileId) {
        CodeFile file = fileRepository.findByFileIdAndIsDeletedFalse(fileId)
                .orElseThrow(() -> new ResourceNotFoundException("File not found with id: " + fileId));

        return CodeFileMapper.toResponse(file);
    }

    @Override
    public List<CodeFileResponse> getFilesByProject(Integer projectId) {
        List<CodeFile> saved =  fileRepository.findByProjectIdAndIsDeletedFalse(projectId);
        return saved.stream()
                .map(CodeFileMapper::toResponse)
                .toList();
    }

    @Override
    public String getFileContent(Integer fileId) {
        CodeFile file = getFileEntityById(fileId);
        return file.getContent();
    }

    @Override
    public CodeFileResponse updateFileContent(Integer fileId, String content, Integer userId) {
        CodeFile file = getFileEntityById(fileId);

        file.setContent(content);
        file.setLastEditedBy(userId);
        file.setSize((long) content.getBytes().length);

        return CodeFileMapper.toResponse(fileRepository.save(file));
    }

    @Override
    public CodeFileResponse renameFile(Integer fileId, String newName) {
        CodeFile file = getFileEntityById(fileId);
        String normalizedNewName = newName.trim();

        String oldPath = file.getPath();
        String parentPath = PathUtil.getParentPath(oldPath);

        String updatedPath;
        if ("folder".equalsIgnoreCase(file.getLanguage())) {
            updatedPath = PathUtil.buildFolderPath(parentPath, normalizedNewName);
        } else {
            updatedPath = PathUtil.buildFilePath(parentPath, normalizedNewName);
        }
        assertPathAvailable(file.getProjectId(), updatedPath, file.getFileId(), "Entry");

        file.setName(normalizedNewName);
        file.setPath(updatedPath);

        if (isFolder(file)) {
            List<CodeFile> projectFiles = fileRepository.findByProjectIdAndIsDeletedFalse(file.getProjectId());
            projectFiles.stream()
                    .filter(candidate -> !candidate.getFileId().equals(file.getFileId()))
                    .filter(candidate -> isDescendantPath(candidate.getPath(), oldPath))
                    .forEach(candidate -> candidate.setPath(rebasePath(candidate.getPath(), oldPath, updatedPath)));
            fileRepository.saveAll(projectFiles);
            return CodeFileMapper.toResponse(file);
        }

        return CodeFileMapper.toResponse(fileRepository.save(file));
    }

    @Override
    public void deleteFile(Integer fileId) {
        CodeFile file = getFileEntityById(fileId);
        if (isFolder(file)) {
            List<CodeFile> projectFiles = fileRepository.findByProjectIdAndIsDeletedFalse(file.getProjectId());
            projectFiles.stream()
                    .filter(candidate -> isDescendantPath(candidate.getPath(), file.getPath()))
                    .forEach(candidate -> candidate.setIsDeleted(true));
            fileRepository.saveAll(projectFiles);
            return;
        }

        file.setIsDeleted(true);
        fileRepository.save(file);
    }

    @Override
    public CodeFileResponse restoreFile(Integer fileId) {
        CodeFile file = fileRepository.findById(fileId)
                .orElseThrow(() -> new ResourceNotFoundException("File not found with id: " + fileId));

        file.setIsDeleted(false);
        return CodeFileMapper.toResponse(fileRepository.save(file));
    }

    @Override
    public CodeFileResponse moveFile(Integer fileId, String newPath) {
        CodeFile file = getFileEntityById(fileId);

        String normalizedPath = PathUtil.normalizePath(newPath);
        if ("folder".equalsIgnoreCase(file.getLanguage()) && !normalizedPath.endsWith("/")) {
            normalizedPath = normalizedPath + "/";
        }
        assertPathAvailable(file.getProjectId(), normalizedPath, file.getFileId(), "Entry");
        file.setPath(normalizedPath);

        return CodeFileMapper.toResponse(fileRepository.save(file));
    }

    @Override
    public CodeFileResponse createFolder(Integer projectId, String folderName, String path, Integer createdById) {
        String normalizedFolderName = folderName.trim();
        String folderPath = PathUtil.buildFolderPath(path, normalizedFolderName);
        assertPathAvailable(projectId, folderPath, null, "Folder");

        CodeFile folder = CodeFile.builder()
                .projectId(projectId)
                .name(normalizedFolderName)
                .path(folderPath)
                .language("folder")
                .content("")
                .size(0L)
                .createdById(createdById)
                .lastEditedBy(createdById)
                .isDeleted(false)
                .build();

        return CodeFileMapper.toResponse(fileRepository.save(folder));
    }

    @Override
    public List<CodeFileResponse> getFileTree(Integer projectId) {
        return fileRepository.findByProjectIdAndIsDeletedFalse(projectId)
                .stream()
                .sorted((a, b) -> a.getPath().compareToIgnoreCase(b.getPath()))
                .map(CodeFileMapper::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    public List<CodeFileResponse> searchInProject(Integer projectId, String keyword) {
        String lowerKeyword = keyword.toLowerCase();

        return fileRepository.findByProjectIdAndIsDeletedFalse(projectId)
                .stream()
                .filter(file ->
                        (file.getName() != null && file.getName().toLowerCase().contains(lowerKeyword)) ||
                                (file.getPath() != null && file.getPath().toLowerCase().contains(lowerKeyword)) ||
                                (file.getContent() != null && file.getContent().toLowerCase().contains(lowerKeyword))
                )
                .map(CodeFileMapper::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    public List<CodeFileResponse> getPublicFileTree(Integer projectId) {
        ensurePublicProject(projectId);
        return getFileTree(projectId);
    }

    @Override
    public String getPublicFileContent(Integer fileId) {
        CodeFile file = getFileEntityById(fileId);
        ensurePublicProject(file.getProjectId());
        return file.getContent();
    }

    private CodeFile getFileEntityById(Integer fileId){
        return fileRepository.findByFileIdAndIsDeletedFalse(fileId)
                .orElseThrow(() -> new ResourceNotFoundException("File not found with id: " + fileId));

    }

    private void ensurePublicProject(Integer projectId) {
        if (!publicProjectClient.isPublicProject(projectId)) {
            throw new ResourceNotFoundException("Public project not found with id: " + projectId);
        }
    }

    private void assertPathAvailable(Integer projectId, String candidatePath, Integer currentFileId, String entryLabel) {
        Optional<CodeFile> existing = fileRepository.findByProjectIdAndPathIgnoreCaseAndIsDeletedFalse(projectId, candidatePath);
        if (existing.isPresent() && (currentFileId == null || !existing.get().getFileId().equals(currentFileId))) {
            throw new IllegalArgumentException(entryLabel + " already exists at path: " + candidatePath);
        }

        String comparableCandidatePath = toComparablePath(candidatePath);
        boolean comparableConflict = fileRepository.findByProjectIdAndIsDeletedFalse(projectId)
                .stream()
                .anyMatch(file ->
                        (currentFileId == null || !file.getFileId().equals(currentFileId))
                                && toComparablePath(file.getPath()).equals(comparableCandidatePath)
                );
        if (comparableConflict) {
            throw new IllegalArgumentException(entryLabel + " already exists at path: " + candidatePath);
        }
    }

    private String toComparablePath(String path) {
        String normalized = PathUtil.normalizePath(path);
        if (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized.toLowerCase();
    }

    private boolean isFolder(CodeFile file) {
        return file.getLanguage() != null && "folder".equalsIgnoreCase(file.getLanguage());
    }

    private boolean isDescendantPath(String candidatePath, String parentPath) {
        String comparableCandidate = toComparablePath(candidatePath);
        String comparableParent = toComparablePath(parentPath);
        return comparableCandidate.equals(comparableParent)
                || comparableCandidate.startsWith(comparableParent + "/");
    }

    private String rebasePath(String originalPath, String oldBasePath, String newBasePath) {
        String normalizedOriginal = PathUtil.normalizePath(originalPath);
        String normalizedOldBase = PathUtil.normalizePath(oldBasePath);
        String normalizedNewBase = PathUtil.normalizePath(newBasePath);

        if (normalizedOriginal.equalsIgnoreCase(normalizedOldBase)) {
            return normalizedNewBase;
        }

        String suffix = normalizedOriginal.substring(normalizedOldBase.length());
        return normalizedNewBase + suffix;
    }
}
