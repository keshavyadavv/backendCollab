package com.codesync.notification.service.implementation;

import com.codesync.notification.dto.AdminUserSummaryDto;
import com.codesync.notification.dto.NotificationRequestDto;
import com.codesync.notification.dto.NotificationResponseDto;
import com.codesync.notification.dto.UserProfileDto;
import com.codesync.notification.entity.Notification;
import com.codesync.notification.exception.ResourceNotFoundException;
import com.codesync.notification.feignclient.UserClient;
import com.codesync.notification.repository.NotificationRepository;
import com.codesync.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class NotificationServiceImpl implements NotificationService {

    private final NotificationRepository repository;
    private final SimpMessagingTemplate messagingTemplate;
    private final UserClient userClient;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    @Value("${spring.mail.username:}")
    private String mailFrom;

    @Value("${app.frontend-url:http://localhost:5173}")
    private String frontendUrl;

    @Override
    public NotificationResponseDto createNotification(NotificationRequestDto request) {
        validateDirectNotification(request);
        Notification saved = repository.save(Notification.builder()
                .actorId(request.getActorId())
                .recipientId(request.getRecipientId())
                .relatedId(request.getRelatedId())
                .relatedType(request.getType())
                .title(resolveTitle(request.getType(), request.getMessage()))
                .type(request.getType())
                .message(request.getMessage())
                .deepLinkUrl(request.getDeepLinkUrl())
                .isRead(false)
                .broadcast(false)
                .build());
        publishUnreadCount(saved.getRecipientId());
        maybeSendEmail(saved);
        return toDto(saved);
    }

    @Override
    public NotificationResponseDto broadcastNotification(Integer actorId, String type, String message, String deepLinkUrl) {
        return broadcastNotification(actorId, null, type, message, deepLinkUrl);
    }

    @Override
    public NotificationResponseDto broadcastNotification(Integer actorId, List<Integer> recipientIds, String type, String message, String deepLinkUrl) {
        validateBroadcast(type, message);
        int resolvedActorId = actorId != null ? actorId : 0;

        List<AdminUserSummaryDto> recipients = userClient.getActiveDevelopers().stream()
                .filter(user -> user.getUserId() != null)
                .filter(user -> !Objects.equals(user.getUserId(), actorId))
                .filter(user -> recipientIds == null || recipientIds.isEmpty() || recipientIds.contains(user.getUserId()))
                .toList();

        if (recipients.isEmpty()) {
            throw new IllegalArgumentException("No recipients available for broadcast");
        }

        List<Notification> notifications = recipients.stream()
                .map(user -> Notification.builder()
                        .actorId(resolvedActorId)
                        .recipientId(user.getUserId())
                        .relatedId(null)
                        .relatedType(type)
                        .title(resolveTitle(type, message))
                        .type(type)
                        .message(message)
                        .deepLinkUrl(deepLinkUrl)
                        .isRead(false)
                        .broadcast(true)
                        .build())
                .toList();

        List<Notification> saved = repository.saveAll(notifications);
        saved.stream()
                .map(Notification::getRecipientId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(java.util.LinkedHashSet::new))
                .forEach(this::publishUnreadCount);

        messagingTemplate.convertAndSend("/topic/notifications/broadcast", Map.of(
                "type", type,
                "message", message,
                "deepLinkUrl", deepLinkUrl,
                "count", saved.size()
        ));

        return toDto(saved.get(0));
    }

    @Override
    public List<NotificationResponseDto> getNotificationsForUser(Integer recipientId) {
        return repository.findByRecipientIdOrderByCreatedAtDesc(recipientId)
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    public long countUnread(Integer recipientId) {
        return repository.countByRecipientIdAndIsReadFalse(recipientId);
    }

    @Override
    public NotificationResponseDto markRead(Long notificationId) {
        Notification notification = repository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + notificationId));
        notification.setIsRead(true);
        Notification updated = repository.save(notification);
        publishUnreadCount(notification.getRecipientId());
        return toDto(updated);
    }

    @Override
    public void markAllRead(Integer recipientId) {
        repository.markAllReadByRecipientId(recipientId);
        publishUnreadCount(recipientId);
    }

    private NotificationResponseDto toDto(Notification notification) {
        return NotificationResponseDto.builder()
                .notificationId(notification.getNotificationId())
                .actorId(notification.getActorId())
                .recipientId(notification.getRecipientId())
                .relatedId(notification.getRelatedId())
                .type(notification.getType())
                .message(notification.getMessage())
                .deepLinkUrl(notification.getDeepLinkUrl())
                .isRead(notification.getIsRead())
                .broadcast(notification.getBroadcast())
                .createdAt(notification.getCreatedAt())
                .build();
    }

    private void publishUnreadCount(Integer recipientId) {
        if (recipientId == null || recipientId <= 0) {
            return;
        }
        long unreadCount = repository.countByRecipientIdAndIsReadFalse(recipientId);
        messagingTemplate.convertAndSend("/topic/notifications/" + recipientId + "/count", Map.of(
                "recipientId", recipientId,
                "unreadCount", unreadCount
        ));
    }

    private void maybeSendEmail(Notification notification) {
        if (notification == null || notification.getRecipientId() == null) {
            return;
        }
        String type = notification.getType();
        if (!Set.of("SESSION_INVITE", "COMMENT_MENTION").contains(type)) {
            return;
        }

        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null) {
            log.debug("Mail sender not configured; skipping email for notification {}", notification.getNotificationId());
            return;
        }

        try {
            UserProfileDto userProfile = userClient.getUserProfile(notification.getRecipientId());
            if (userProfile == null || userProfile.getEmail() == null || userProfile.getEmail().isBlank()) {
                return;
            }

            String subject = "SESSION_INVITE".equals(type)
                    ? "CodeSync session invitation"
                    : "You were mentioned in a CodeSync comment";

            String fullLink = buildFullLink(notification.getDeepLinkUrl());

            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(userProfile.getEmail());
            if (mailFrom != null && !mailFrom.isBlank()) {
                message.setFrom(mailFrom);
            }
            message.setSubject(subject);
            message.setText(notification.getMessage() + "\n\nOpen: " + fullLink + "\n");

            mailSender.send(message);
        } catch (Exception ex) {
            log.warn("Failed to send email for notification {}: {}", notification.getNotificationId(), ex.getMessage());
        }
    }

    private String buildFullLink(String deepLinkUrl) {
        if (deepLinkUrl == null || deepLinkUrl.isBlank()) {
            return frontendUrl;
        }
        if (deepLinkUrl.startsWith("http://") || deepLinkUrl.startsWith("https://")) {
            return deepLinkUrl;
        }
        String normalizedFrontend = frontendUrl.endsWith("/") ? frontendUrl.substring(0, frontendUrl.length() - 1) : frontendUrl;
        String normalizedPath = deepLinkUrl.startsWith("/") ? deepLinkUrl : "/" + deepLinkUrl;
        return normalizedFrontend + normalizedPath;
    }

    private void validateBroadcast(String type, String message) {
        if (type == null || type.isBlank()) {
            throw new IllegalArgumentException("Broadcast type is required");
        }
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("Broadcast message is required");
        }
    }

    private void validateDirectNotification(NotificationRequestDto request) {
        if (request.getActorId() == null) {
            throw new IllegalArgumentException("Authenticated sender could not be resolved");
        }
        if (Objects.equals(request.getActorId(), request.getRecipientId())) {
            throw new IllegalArgumentException("You cannot send a notification to yourself");
        }

        UserProfileDto recipient = userClient.getUserProfile(request.getRecipientId());
        if (recipient == null || recipient.getUserId() == null) {
            throw new IllegalArgumentException("Recipient not found");
        }
    }

    private String resolveTitle(String type, String message) {
        if (type != null && !type.isBlank()) {
            return type;
        }
        if (message == null || message.isBlank()) {
            return "Notification";
        }
        String compact = message.trim();
        return compact.length() <= 255 ? compact : compact.substring(0, 255);
    }
}
