package com.codesync.collab.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class EditBatchRequest {

    private Integer userId;
    private Integer baseRevision;
    private List<EditOperationRequest> operations;
    private String content;
}
