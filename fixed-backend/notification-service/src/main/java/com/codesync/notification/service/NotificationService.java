package com.codesync.notification.service;

import com.codesync.notification.dto.NotificationRequestDto;
import com.codesync.notification.dto.NotificationResponseDto;

import java.util.List;

public interface NotificationService {

    NotificationResponseDto createNotification(NotificationRequestDto request);

    NotificationResponseDto broadcastNotification(Integer actorId, String type, String message, String deepLinkUrl);

    NotificationResponseDto broadcastNotification(Integer actorId, List<Integer> recipientIds, String type, String message, String deepLinkUrl);

    List<NotificationResponseDto> getNotificationsForUser(Integer recipientId);

    long countUnread(Integer recipientId);

    NotificationResponseDto markRead(Long notificationId);

    void markAllRead(Integer recipientId);
}
