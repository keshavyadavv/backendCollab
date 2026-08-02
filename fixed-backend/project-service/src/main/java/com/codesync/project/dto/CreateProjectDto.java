package com.codesync.project.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateProjectDto {

    @NotBlank(message = "Project name is required")
    @Size(min = 3, max = 60, message = "Project name must be between 3 and 60 characters")
    @Pattern(
            regexp = "^[A-Za-z0-9][A-Za-z0-9 _.-]{2,59}$",
            message = "Project name can use letters, numbers, spaces, dots, underscores, and hyphens"
    )
    private String name;

    @NotBlank(message = "Description is required")
    @Size(min = 20, max = 500, message = "Description must be between 20 and 500 characters")
    private String description;


    @NotBlank(message = "Visibility is required")
    @Pattern(regexp = "^(PUBLIC|PRIVATE)$", message = "Visibility must be either PUBLIC or PRIVATE")
    private String visibility; // PUBLIC or PRIVATE

    @NotBlank(message = "Language is required")
    @Pattern(
            regexp = "^(JavaScript|Python|Java|C\\+\\+|Go|Rust)$",
            message = "Language must be one of JavaScript, Python, Java, C++, Go, or Rust"
    )
    private String language;
}
