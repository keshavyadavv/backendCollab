package com.codesync.file.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateFolderRequest {

    @NotNull
    private Integer projectId;

    @NotBlank(message = "Folder name is required")
    @Size(max = 80, message = "Folder name must be 80 characters or fewer")
    @Pattern(
            regexp = "^(?!\\.{1,2}$)[A-Za-z0-9][A-Za-z0-9._-]{0,79}$",
            message = "Folder name must start with a letter or number and can use letters, numbers, dots, underscores, or hyphens"
    )
    private String folderName;

    @NotBlank(message = "Path is required")
    private String path;

    @NotNull
    private Integer createdById;
}
