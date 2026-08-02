package com.codesync.collab.controller;

import com.codesync.collab.dto.DocumentSyncMessage;
import com.codesync.collab.dto.EditBatchRequest;
import com.codesync.collab.service.CollabDocumentService;
import com.codesync.collab.service.CollabService;
import com.codesync.collab.service.FileLockService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

import java.util.Map;

@Controller
@Slf4j
@RequiredArgsConstructor
public class CollabMessageController {

    private final SimpMessagingTemplate messagingTemplate;
    private final FileLockService fileLockService;
    private final CollabDocumentService collabDocumentService;
    private final CollabService collabService;

    /**
     * Receives edit operations, applies OT transformation on the server, and broadcasts
     * the authoritative document state to all participants.
     */
    @MessageMapping("/session/{sessionId}/edit")
    public void processEdit(
            @DestinationVariable String sessionId,
            @Payload EditBatchRequest payload) {

        if (payload == null || payload.getUserId() == null) {
            log.warn("Edit message missing userId for session {}", sessionId);
            return;
        }

        DocumentSyncMessage syncMessage = collabDocumentService.applyEdit(sessionId, payload);
        collabService.touchSession(sessionId);

        messagingTemplate.convertAndSend("/topic/session/" + sessionId + "/document", syncMessage);
        messagingTemplate.convertAndSend("/topic/session/" + sessionId + "/edit", syncMessage);
        log.debug("Applied OT edit for session {} from user {} at revision {}",
                sessionId,
                payload.getUserId(),
                syncMessage.getRevision());
    }

    /**
     * Cursor movement broadcast to all participants.
     */
    @MessageMapping("/session/{sessionId}/cursor")
    public void processCursor(
            @DestinationVariable String sessionId,
            @Payload Map<String, Object> payload) {
        collabService.touchSession(sessionId);
        messagingTemplate.convertAndSend("/topic/session/" + sessionId + "/cursor", payload);
    }

    /**
     * FIXED: Lock request - acquires lock if free and broadcasts lock state.
     */
    @MessageMapping("/session/{sessionId}/request-lock")
    public void requestLock(
            @DestinationVariable String sessionId,
            @Payload Map<String, Object> payload) {
        Object userIdObj = payload.get("userId");
        if (userIdObj == null) return;
        Integer userId = ((Number) userIdObj).intValue();
        boolean acquired = fileLockService.acquireLock(sessionId, userId);
        collabService.touchSession(sessionId);
        log.info("Lock request for session {} by user {} - acquired: {}", sessionId, userId, acquired);
    }

    /**
     * FIXED: Lock release - releases lock and broadcasts cleared lock state.
     */
    @MessageMapping("/session/{sessionId}/release-lock")
    public void releaseLock(
            @DestinationVariable String sessionId,
            @Payload Map<String, Object> payload) {
        Object userIdObj = payload.get("userId");
        if (userIdObj == null) return;
        Integer userId = ((Number) userIdObj).intValue();
        fileLockService.releaseLock(sessionId, userId);
        collabService.touchSession(sessionId);
        log.info("Lock released for session {} by user {}", sessionId, userId);
    }

    /**
     * Ping/heartbeat - keeps connection alive.
     */
    @MessageMapping("/session/{sessionId}/ping")
    public void ping(
            @DestinationVariable String sessionId,
            @Payload Map<String, Object> payload) {
        collabService.touchSession(sessionId);
        messagingTemplate.convertAndSend("/topic/session/" + sessionId + "/pong",
                Map.of("type", "PONG", "sessionId", sessionId));
    }
}
