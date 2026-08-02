package com.codesync.comment.repository;

import com.codesync.comment.entity.CodeReviewComment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CodeReviewCommentRepository extends JpaRepository<CodeReviewComment, Long> {

    List<CodeReviewComment> findByProjectIdAndDeletedFalseOrderByCreatedAtAsc(Integer projectId);

    List<CodeReviewComment> findByFileIdAndDeletedFalseOrderByCreatedAtAsc(Integer fileId);

    List<CodeReviewComment> findByParentCommentIdAndDeletedFalseOrderByCreatedAtAsc(Long parentCommentId);
}
