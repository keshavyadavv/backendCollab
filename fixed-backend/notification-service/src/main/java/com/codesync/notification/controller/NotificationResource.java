package com.codesync.notification.controller;

import com.codesync.notification.dto.BroadcastNotificationRequestDto;
import com.codesync.notification.dto.NotificationRequestDto;
import com.codesync.notification.dto.NotificationResponseDto;
import com.codesync.notification.feignclient.UserClient;
import com.codesync.notification.service.NotificationService;
import feign.FeignException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Objects;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationResource {

    private final NotificationService notificationService;
    private final UserClient userClient;

    @PostMapping
    public ResponseEntity<NotificationResponseDto> createNotification(@Valid @RequestBody NotificationRequestDto request) {
        request.setActorId(resolveCurrentUserId());
        return ResponseEntity.status(HttpStatus.CREATED).body(notificationService.createNotification(request));
    }

    @PostMapping("/broadcast")
    public ResponseEntity<NotificationResponseDto> broadcast(@Valid @RequestBody BroadcastNotificationRequestDto body) {
        ensureAdminRole();
        return ResponseEntity.status(HttpStatus.CREATED).body(
                notificationService.broadcastNotification(
                        resolveCurrentUserId(),
                        body.getRecipientIds(),
                        body.getType(),
                        body.getMessage(),
                        body.getDeepLinkUrl())
        );
    }

    @GetMapping("/user/{recipientId}")
    public ResponseEntity<List<NotificationResponseDto>> getNotificationsForUser(@PathVariable Integer recipientId) {
        ensureSelfOrAdmin(recipientId);
        return ResponseEntity.ok(notificationService.getNotificationsForUser(recipientId));
    }

    @GetMapping("/user/{recipientId}/unread-count")
    public ResponseEntity<Long> countUnread(@PathVariable Integer recipientId) {
        ensureSelfOrAdmin(recipientId);
        return ResponseEntity.ok(notificationService.countUnread(recipientId));
    }

    @PutMapping("/{notificationId}/read")
    public ResponseEntity<NotificationResponseDto> markRead(@PathVariable Long notificationId) {
        return ResponseEntity.ok(notificationService.markRead(notificationId));
    }

    @PutMapping("/user/{recipientId}/read-all")
    public ResponseEntity<String> markAllRead(@PathVariable Integer recipientId) {
        ensureSelfOrAdmin(recipientId);
        notificationService.markAllRead(recipientId);
        return ResponseEntity.ok("All notifications marked as read");
    }

    private Integer resolveCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        Object details = authentication.getDetails();
        if (details instanceof Integer userId) {
            return userId;
        }
        if (details instanceof Number number) {
            return number.intValue();
        }
        String userIdHeader = currentHeader("X-User-Id");
        if (userIdHeader != null && !userIdHeader.isBlank()) {
            try {
                return Integer.valueOf(userIdHeader);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        try {
            Long userId = userClient.getUserIdByUsername(authentication.getName());
            return userId != null ? userId.intValue() : null;
        } catch (FeignException.NotFound ex) {
            return null;
        }
    }

    private void ensureAdminRole() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String forwardedRole = currentHeader("X-Role");
        if (forwardedRole != null && ("ROLE_ADMIN".equalsIgnoreCase(forwardedRole)
                || "ADMIN".equalsIgnoreCase(forwardedRole)
                || "ROLE_SUPER_ADMIN".equalsIgnoreCase(forwardedRole)
                || "SUPER_ADMIN".equalsIgnoreCase(forwardedRole))) {
            return;
        }
        if (authentication == null
                || authentication.getAuthorities() == null
                || authentication.getAuthorities().stream().noneMatch(a ->
                        "ROLE_ADMIN".equalsIgnoreCase(a.getAuthority())
                                || "ROLE_SUPER_ADMIN".equalsIgnoreCase(a.getAuthority()))) {
            throw new AccessDeniedException("Only admins can send broadcast notifications");
        }
    }

    private void ensureSelfOrAdmin(Integer recipientId) {
        Integer currentUserId = resolveCurrentUserId();
        String forwardedRole = currentHeader("X-Role");
        boolean isAdmin = (forwardedRole != null && ("ROLE_ADMIN".equalsIgnoreCase(forwardedRole)
                || "ADMIN".equalsIgnoreCase(forwardedRole)
                || "ROLE_SUPER_ADMIN".equalsIgnoreCase(forwardedRole)
                || "SUPER_ADMIN".equalsIgnoreCase(forwardedRole)))
                || (SecurityContextHolder.getContext().getAuthentication() != null
                && SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equalsIgnoreCase(a.getAuthority())
                        || "ROLE_SUPER_ADMIN".equalsIgnoreCase(a.getAuthority())));
        if (!isAdmin && !Objects.equals(currentUserId, recipientId)) {
            throw new AccessDeniedException("You can only access your own notifications");
        }
    }

    private String currentHeader(String name) {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attributes == null ? null : attributes.getRequest().getHeader(name);
    }
}
