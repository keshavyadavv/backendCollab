package com.codesync.comment.controller;

import com.codesync.comment.dto.CommentRequestDto;
import com.codesync.comment.dto.CommentResponseDto;
import com.codesync.comment.service.CodeReviewCommentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/comments")
@RequiredArgsConstructor
public class CommentResource {

    private final CodeReviewCommentService commentService;

    @PostMapping
    public ResponseEntity<CommentResponseDto> addComment(@Valid @RequestBody CommentRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(commentService.addComment(request));
    }

    @PostMapping("/{parentCommentId}/reply")
    public ResponseEntity<CommentResponseDto> reply(@PathVariable Long parentCommentId,
                                                    @Valid @RequestBody CommentRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(commentService.replyToComment(parentCommentId, request));
    }

    @PutMapping("/{commentId}")
    public ResponseEntity<CommentResponseDto> editComment(@PathVariable Long commentId,
                                                          @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(commentService.editComment(commentId, body.get("content")));
    }

    @PutMapping("/{commentId}/resolve")
    public ResponseEntity<CommentResponseDto> resolveComment(@PathVariable Long commentId,
                                                             @RequestParam boolean resolved) {
        return ResponseEntity.ok(commentService.resolveComment(commentId, resolved));
    }

    @DeleteMapping("/{commentId}")
    public ResponseEntity<String> deleteComment(@PathVariable Long commentId) {
        commentService.deleteComment(commentId);
        return ResponseEntity.ok("Comment deleted successfully");
    }

    @GetMapping("/project/{projectId}")
    public ResponseEntity<List<CommentResponseDto>> getProjectComments(@PathVariable Integer projectId) {
        return ResponseEntity.ok(commentService.getProjectComments(projectId));
    }

    @GetMapping("/file/{fileId}")
    public ResponseEntity<List<CommentResponseDto>> getFileComments(@PathVariable Integer fileId) {
        return ResponseEntity.ok(commentService.getFileComments(fileId));
    }
}
