package com.codesync.file.dto;


import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CodeFileRequest {

    @NotNull
    private Integer projectId;

    @NotBlank(message = "File name is required")
    @Size(max = 80, message = "File name must be 80 characters or fewer")
    @Pattern(
            regexp = "^(?!\\.{1,2}$)[A-Za-z0-9][A-Za-z0-9._-]{0,79}$",
            message = "File name must start with a letter or number and can use letters, numbers, dots, underscores, or hyphens"
    )
    private String name;

    @NotBlank(message = "Path is required")
    private String path;

    private String language;

    private String content = "";

    @NotNull
    private Integer createdById;
}
