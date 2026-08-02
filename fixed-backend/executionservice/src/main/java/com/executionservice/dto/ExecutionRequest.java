package com.executionservice.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import lombok.Data;

@Data
public class ExecutionRequest {
    private Integer projectId;
    private Integer fileId;
    private Integer userId;
    private String language;
    private String sourceCode;
    @JsonAlias({"input"})
    private String stdin;
}
