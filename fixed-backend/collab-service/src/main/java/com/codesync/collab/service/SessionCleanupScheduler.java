package com.codesync.collab.service;

import com.codesync.collab.dto.SessionEndedMessage;
import com.codesync.collab.entity.CollabSession;
import com.codesync.collab.repository.CollabRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class SessionCleanupScheduler {

    private final CollabRepository collabRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final CollabDocumentService collabDocumentService;

    @Scheduled(fixedDelayString = "${collab.cleanup.interval-ms:60000}")
    @Transactional
    public void endInactiveSessions() {
        LocalDateTime threshold = LocalDateTime.now().minusMinutes(30);
        List<CollabSession> staleSessions = collabRepository.findByStatusAndLastActivityAtBefore("ACTIVE", threshold);
        if (staleSessions.isEmpty()) {
            return;
        }

        for (CollabSession session : staleSessions) {
            session.setStatus("ENDED");
            session.setEndedAt(LocalDateTime.now());
            if (session.getParticipants() != null) {
                session.getParticipants().forEach(participant -> {
                    if (participant.getLeftAt() == null) {
                        participant.setLeftAt(LocalDateTime.now());
                    }
                });
            }
            collabRepository.save(session);
            collabDocumentService.clearSessionState(session.getSessionId());

            SessionEndedMessage endedMessage = SessionEndedMessage.builder()
                    .sessionId(session.getSessionId())
                    .endedByUserId(null)
                    .build();
            messagingTemplate.convertAndSend("/topic/session/" + session.getSessionId(), endedMessage);
            log.info("Ended inactive session {} after 30 minutes of inactivity", session.getSessionId());
        }
    }
}
