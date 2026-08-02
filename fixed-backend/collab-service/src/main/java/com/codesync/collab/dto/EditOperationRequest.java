package com.codesync.collab.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class EditOperationRequest {

    private Integer position;
    private Integer deleteCount;
    private String insertText;
}
