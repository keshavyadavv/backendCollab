package com.codesync.comment.service;

import com.codesync.comment.dto.CommentRequestDto;
import com.codesync.comment.dto.CommentResponseDto;

import java.util.List;

public interface CodeReviewCommentService {

    CommentResponseDto addComment(CommentRequestDto request);

    CommentResponseDto replyToComment(Long parentCommentId, CommentRequestDto request);

    CommentResponseDto editComment(Long commentId, String content);

    CommentResponseDto resolveComment(Long commentId, boolean resolved);

    void deleteComment(Long commentId);

    List<CommentResponseDto> getProjectComments(Integer projectId);

    List<CommentResponseDto> getFileComments(Integer fileId);
}
