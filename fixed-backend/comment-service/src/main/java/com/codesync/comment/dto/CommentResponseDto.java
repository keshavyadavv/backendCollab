package com.codesync.comment.dto;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class CommentResponseDto {

    private Long commentId;
    private Integer projectId;
    private Integer fileId;
    private Integer authorId;
    private Integer lineNumber;
    private Integer snapshotId;
    private Long parentCommentId;
    private String content;
    private Boolean resolved;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
