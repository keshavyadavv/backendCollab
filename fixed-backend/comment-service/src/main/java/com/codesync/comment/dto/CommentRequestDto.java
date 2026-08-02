package com.codesync.comment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CommentRequestDto {

    @NotNull
    private Integer projectId;

    @NotNull
    private Integer fileId;

    @NotNull
    private Integer authorId;

    @NotNull
    private Integer lineNumber;

    private Integer snapshotId;
    private Long parentCommentId;

    @NotBlank
    private String content;
}
