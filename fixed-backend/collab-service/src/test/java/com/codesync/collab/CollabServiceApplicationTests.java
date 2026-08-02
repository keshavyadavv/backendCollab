package com.codesync.collab;

import com.codesync.collab.entity.CollabSession;
import com.codesync.collab.repository.CollabRepository;
import com.codesync.collab.service.FileLockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CollabServiceApplicationTests {

    @Mock
    private CollabRepository collabRepository;

    private RecordingMessageChannel messageChannel;
    private SimpMessagingTemplate messagingTemplate;

    private FileLockService fileLockService;
    private CollabSession session;

    @BeforeEach
    void setUp() {
        messageChannel = new RecordingMessageChannel();
        messagingTemplate = new SimpMessagingTemplate(messageChannel);
        fileLockService = new FileLockService(collabRepository, messagingTemplate);
        session = new CollabSession();
        session.setSessionId("session-1");
    }

    @Test
    void acquireLockAssignsFreeSessionToRequester() {
        when(collabRepository.findById("session-1")).thenReturn(Optional.of(session));
        when(collabRepository.save(session)).thenReturn(session);

        boolean acquired = fileLockService.acquireLock("session-1", 7);

        assertThat(acquired).isTrue();
        assertThat(session.getActiveEditorUserId()).isEqualTo(7);
        verify(collabRepository).save(session);
        assertThat(messageChannel.sentCount()).isEqualTo(1);
        assertThat(messageChannel.lastDestination()).contains("session-1");
    }

    @Test
    void acquireLockRejectsRequesterWhenAnotherUserHoldsLock() {
        session.setActiveEditorUserId(3);
        when(collabRepository.findById("session-1")).thenReturn(Optional.of(session));

        boolean acquired = fileLockService.acquireLock("session-1", 7);

        assertThat(acquired).isFalse();
        assertThat(session.getActiveEditorUserId()).isEqualTo(3);
        assertThat(messageChannel.sentCount()).isEqualTo(1);
        assertThat(messageChannel.lastDestination()).contains("session-1");
    }

    @Test
    void releaseLockClearsOnlyWhenRequesterOwnsLock() {
        session.setActiveEditorUserId(7);
        when(collabRepository.findById("session-1")).thenReturn(Optional.of(session));
        when(collabRepository.save(session)).thenReturn(session);

        fileLockService.releaseLock("session-1", 7);

        assertThat(session.getActiveEditorUserId()).isNull();
        verify(collabRepository).save(session);
        assertThat(messageChannel.sentCount()).isEqualTo(1);
        assertThat(messageChannel.lastDestination()).contains("session-1");
    }

    @Test
    void acquireLockReturnsFalseWhenSessionDoesNotExist() {
        when(collabRepository.findById("missing")).thenReturn(Optional.empty());

        boolean acquired = fileLockService.acquireLock("missing", 7);

        assertThat(acquired).isFalse();
        assertThat(messageChannel.sentCount()).isZero();
    }

    @Test
    void acquireLockReturnsTrueWhenRequesterAlreadyOwnsLock() {
        session.setActiveEditorUserId(7);
        when(collabRepository.findById("session-1")).thenReturn(Optional.of(session));
        when(collabRepository.save(session)).thenReturn(session);

        boolean acquired = fileLockService.acquireLock("session-1", 7);

        assertThat(acquired).isTrue();
        assertThat(session.getActiveEditorUserId()).isEqualTo(7);
        verify(collabRepository).save(session);
        assertThat(messageChannel.sentCount()).isEqualTo(1);
        assertThat(messageChannel.lastDestination()).contains("session-1");
    }

    @Test
    void releaseLockDoesNothingWhenRequesterDoesNotOwnLock() {
        session.setActiveEditorUserId(3);
        when(collabRepository.findById("session-1")).thenReturn(Optional.of(session));

        fileLockService.releaseLock("session-1", 7);

        assertThat(session.getActiveEditorUserId()).isEqualTo(3);
        verify(collabRepository, never()).save(session);
        assertThat(messageChannel.sentCount()).isZero();
    }

    private static final class RecordingMessageChannel implements MessageChannel {

        private final List<Message<?>> sentMessages = new ArrayList<>();

        @Override
        public boolean send(Message<?> message) {
            sentMessages.add(message);
            return true;
        }

        @Override
        public boolean send(Message<?> message, long timeout) {
            sentMessages.add(message);
            return true;
        }

        int sentCount() {
            return sentMessages.size();
        }

        String lastDestination() {
            if (sentMessages.isEmpty()) {
                return null;
            }
            Object destination = sentMessages.get(sentMessages.size() - 1)
                    .getHeaders()
                    .get(SimpMessageHeaderAccessor.DESTINATION_HEADER);
            return destination == null ? null : destination.toString();
        }
    }
}
