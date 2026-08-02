package com.executionservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CachedExecutionResult {
    private String language;
    private String sourceCode;
    private String stdin;
    private String stdout;
    private String stderr;
    private Integer exitCode;
    private Long memoryUsedKb;
    private String status;
    private String errorMessage;
}
