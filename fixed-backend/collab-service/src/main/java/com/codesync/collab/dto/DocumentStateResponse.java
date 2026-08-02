package com.codesync.collab.dto;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class DocumentStateResponse {

    private String sessionId;
    private Integer revision;
    private String content;
}
