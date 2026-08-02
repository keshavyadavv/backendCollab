package com.codesync.collab.dto;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class DocumentSyncMessage {

    private String sessionId;
    private Integer revision;
    private String content;
    private Integer userId;
}
