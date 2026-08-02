package com.codesync.comment.service.implementation;

import com.codesync.comment.dto.CommentRequestDto;
import com.codesync.comment.dto.CommentResponseDto;
import com.codesync.comment.dto.NotificationRequestDto;
import com.codesync.comment.dto.ProjectMemberResponseDto;
import com.codesync.comment.dto.UserProfileDto;
import com.codesync.comment.entity.CodeReviewComment;
import com.codesync.comment.exception.ResourceNotFoundException;
import com.codesync.comment.feignclient.NotificationClient;
import com.codesync.comment.feignclient.ProjectClient;
import com.codesync.comment.feignclient.UserClient;
import com.codesync.comment.repository.CodeReviewCommentRepository;
import com.codesync.comment.service.CodeReviewCommentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class CodeReviewCommentServiceImpl implements CodeReviewCommentService {

    private final CodeReviewCommentRepository repository;
    private final ProjectClient projectClient;
    private final NotificationClient notificationClient;
    private final UserClient userClient;

    private static final Pattern MENTION_PATTERN = Pattern.compile("@([A-Za-z0-9._-]{2,50})");

    @Override
    public CommentResponseDto addComment(CommentRequestDto request) {
        CodeReviewComment comment = repository.save(buildEntity(request, null));
        dispatchCommentAddedNotifications(comment);
        dispatchMentionNotifications(comment);
        return toDto(comment);
    }

    @Override
    public CommentResponseDto replyToComment(Long parentCommentId, CommentRequestDto request) {
        repository.findById(parentCommentId)
                .orElseThrow(() -> new ResourceNotFoundException("Parent comment not found: " + parentCommentId));
        CodeReviewComment reply = repository.save(buildEntity(request, parentCommentId));
        dispatchCommentAddedNotifications(reply);
        dispatchMentionNotifications(reply);
        return toDto(reply);
    }

    @Override
    public CommentResponseDto editComment(Long commentId, String content) {
        CodeReviewComment comment = repository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Comment not found: " + commentId));
        comment.setContent(content);
        return toDto(repository.save(comment));
    }

    @Override
    public CommentResponseDto resolveComment(Long commentId, boolean resolved) {
        CodeReviewComment comment = repository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Comment not found: " + commentId));
        comment.setResolved(resolved);
        return toDto(repository.save(comment));
    }

    @Override
    public void deleteComment(Long commentId) {
        CodeReviewComment comment = repository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Comment not found: " + commentId));
        comment.setDeleted(true);
        repository.save(comment);
    }

    @Override
    public List<CommentResponseDto> getProjectComments(Integer projectId) {
        return repository.findByProjectIdAndDeletedFalseOrderByCreatedAtAsc(projectId)
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    public List<CommentResponseDto> getFileComments(Integer fileId) {
        return repository.findByFileIdAndDeletedFalseOrderByCreatedAtAsc(fileId)
                .stream()
                .map(this::toDto)
                .toList();
    }

    private CodeReviewComment buildEntity(CommentRequestDto request, Long parentCommentId) {
        return CodeReviewComment.builder()
                .projectId(request.getProjectId())
                .fileId(request.getFileId())
                .authorId(request.getAuthorId())
                .lineNumber(request.getLineNumber())
                .snapshotId(request.getSnapshotId())
                .parentCommentId(parentCommentId != null ? parentCommentId : request.getParentCommentId())
                .content(request.getContent())
                .resolved(false)
                .deleted(false)
                .build();
    }

    private CommentResponseDto toDto(CodeReviewComment comment) {
        return CommentResponseDto.builder()
                .commentId(comment.getCommentId())
                .projectId(comment.getProjectId())
                .fileId(comment.getFileId())
                .authorId(comment.getAuthorId())
                .lineNumber(comment.getLineNumber())
                .snapshotId(comment.getSnapshotId())
                .parentCommentId(comment.getParentCommentId())
                .content(comment.getContent())
                .resolved(comment.getResolved())
                .createdAt(comment.getCreatedAt())
                .updatedAt(comment.getUpdatedAt())
                .build();
    }

    private void dispatchCommentAddedNotifications(CodeReviewComment comment) {
        try {
            List<ProjectMemberResponseDto> members = projectClient.getProjectMembers(comment.getProjectId());
            Set<Integer> recipients = members.stream()
                    .map(ProjectMemberResponseDto::getUserId)
                    .filter(Objects::nonNull)
                    .filter(userId -> !Objects.equals(userId, comment.getAuthorId()))
                    .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));

            String deepLink = buildCommentDeepLink(comment);
            recipients.forEach(recipientId -> safeCreateNotification(
                    buildNotification(comment, recipientId, "COMMENT_ADDED",
                            "User #" + comment.getAuthorId() + " added a comment on line " + comment.getLineNumber(),
                            deepLink)
            ));
        } catch (Exception ex) {
            log.warn("Failed to dispatch COMMENT_ADDED notifications for comment {}: {}", comment.getCommentId(), ex.getMessage());
        }
    }

    private void dispatchMentionNotifications(CodeReviewComment comment) {
        Set<String> mentionedUsernames = extractMentionedUsernames(comment.getContent());
        if (mentionedUsernames.isEmpty()) {
            return;
        }

        String deepLink = buildCommentDeepLink(comment);
        mentionedUsernames.forEach(username -> {
            try {
                List<UserProfileDto> userMatches = userClient.searchUsers(username);
                userMatches.stream()
                        .filter(user -> user.getUserName() != null && user.getUserName().equalsIgnoreCase(username))
                        .findFirst()
                        .map(UserProfileDto::getUserId)
                        .filter(userId -> !Objects.equals(userId, comment.getAuthorId()))
                        .ifPresent(recipientId -> safeCreateNotification(
                                buildNotification(comment, recipientId, "COMMENT_MENTION",
                                        "User #" + comment.getAuthorId() + " mentioned you in a comment.",
                                        deepLink)
                        ));
            } catch (Exception ex) {
                log.warn("Failed to dispatch COMMENT_MENTION notification for @{}: {}", username, ex.getMessage());
            }
        });
    }

    private NotificationRequestDto buildNotification(CodeReviewComment comment,
                                                     Integer recipientId,
                                                     String type,
                                                     String message,
                                                     String deepLinkUrl) {
        NotificationRequestDto notification = new NotificationRequestDto();
        notification.setActorId(comment.getAuthorId());
        notification.setRecipientId(recipientId);
        notification.setRelatedId(String.valueOf(comment.getCommentId()));
        notification.setType(type);
        notification.setMessage(message);
        notification.setDeepLinkUrl(deepLinkUrl);
        return notification;
    }

    private void safeCreateNotification(NotificationRequestDto requestDto) {
        try {
            notificationClient.createNotification(requestDto);
        } catch (Exception ex) {
            log.warn("Notification dispatch failed for recipient {} and type {}: {}",
                    requestDto.getRecipientId(),
                    requestDto.getType(),
                    ex.getMessage());
        }
    }

    private Set<String> extractMentionedUsernames(String content) {
        Set<String> usernames = new LinkedHashSet<>();
        if (content == null || content.isBlank()) {
            return usernames;
        }
        Matcher matcher = MENTION_PATTERN.matcher(content);
        while (matcher.find()) {
            String username = matcher.group(1);
            if (username != null && !username.isBlank()) {
                usernames.add(username.trim());
            }
        }
        return usernames;
    }

    private String buildCommentDeepLink(CodeReviewComment comment) {
        return "/editor?project=" + comment.getProjectId() + "&file=" + comment.getFileId() + "&line=" + comment.getLineNumber();
    }
}
