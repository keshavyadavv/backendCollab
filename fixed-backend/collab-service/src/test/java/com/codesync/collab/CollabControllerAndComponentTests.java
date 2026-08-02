package com.codesync.collab;

import com.codesync.collab.component.FeignAuthInterceptor;
import com.codesync.collab.component.UserContextFilter;
import com.codesync.collab.controller.CollabMessageController;
import com.codesync.collab.controller.CollabResource;
import com.codesync.collab.dto.CreateCollabSessionRequest;
import com.codesync.collab.dto.CreateCollabSessionResponse;
import com.codesync.collab.dto.DocumentSyncMessage;
import com.codesync.collab.dto.EditBatchRequest;
import com.codesync.collab.dto.JoinSessionRequest;
import com.codesync.collab.dto.ParticipantJoinedMessage;
import com.codesync.collab.dto.ParticipantLeftMessage;
import com.codesync.collab.dto.ParticipantSummary;
import com.codesync.collab.dto.SessionEndedMessage;
import com.codesync.collab.dto.UpdateCursorRequest;
import com.codesync.collab.entity.Participant;
import com.codesync.collab.feignclient.NotificationClient;
import com.codesync.collab.feignclient.UserClient;
import com.codesync.collab.service.CollabDocumentService;
import com.codesync.collab.service.CollabService;
import com.codesync.collab.service.FileLockService;
import feign.RequestTemplate;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CollabControllerAndComponentTests {

    @Mock
    private CollabService collabService;

    @Mock
    private UserClient userClient;

    @Mock
    private FileLockService fileLockService;

    @Mock
    private CollabDocumentService collabDocumentService;

    @Mock
    private NotificationClient notificationClient;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createSessionReturnsCreatedResponse() {
        CollabResource resource = new CollabResource(collabService, userClient, fileLockService, collabDocumentService);
        CreateCollabSessionRequest request = new CreateCollabSessionRequest();
        request.setProjectId(10);
        request.setFileId(20);

        CreateCollabSessionResponse response = new CreateCollabSessionResponse();
        response.setProjectId(10);
        response.setFileId(20);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("alice", "token", List.of()));
        when(collabService.createSession(request)).thenReturn(response);

        var entity = resource.createSession(request);

        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(entity.getBody()).isSameAs(response);
    }

    @Test
    void createSessionRejectsMissingIdentifiers() {
        CollabResource resource = new CollabResource(collabService, userClient, fileLockService, collabDocumentService);
        CreateCollabSessionRequest request = new CreateCollabSessionRequest();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("alice", "token", List.of()));

        RuntimeException ex = assertThrows(RuntimeException.class, () -> resource.createSession(request));

        assertThat(ex.getMessage()).contains("Project ID and File ID are required");
    }

    @Test
    void joinSessionUsesAuthenticatedUserAndRequestValues() {
        CollabResource resource = new CollabResource(collabService, userClient, fileLockService, collabDocumentService);
        JoinSessionRequest request = new JoinSessionRequest();
        request.setRole("viewer");
        request.setPassword("secret");

        Participant participant = new Participant();
        participant.setUserId(99);
        participant.setRole("VIEWER");
        participant.setColor("#123456");
        participant.setCursorLine(4);
        participant.setCursorCol(8);
        participant.setJoinedAt(LocalDateTime.now());

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("alice", "token", List.of()));
        when(userClient.getUserIdByUsername("alice")).thenReturn(99L);
        when(collabService.joinSession("s1", 99, "viewer", "secret")).thenReturn(participant);

        var entity = resource.joinSession("s1", request);

        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(entity.getBody()).extracting(ParticipantSummary::getUserId, ParticipantSummary::getRole)
                .containsExactly(99, "VIEWER");
    }

    @Test
    void leaveSessionReleasesLockForResolvedUser() {
        CollabResource resource = new CollabResource(collabService, userClient, fileLockService, collabDocumentService);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("alice", "token", List.of()));
        when(userClient.getUserIdByUsername("alice")).thenReturn(77L);

        var entity = resource.leaveSession("session-7");

        assertThat(entity.getBody()).contains("Successfully left");
        verify(collabService).leaveSession("session-7", 77);
        verify(fileLockService).releaseLock("session-7", 77);
    }

    @Test
    void updateCursorDelegatesToService() {
        CollabResource resource = new CollabResource(collabService, userClient, fileLockService, collabDocumentService);
        UpdateCursorRequest request = new UpdateCursorRequest();
        request.setCursorLine(15);
        request.setCursorCol(3);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("alice", "token", List.of()));
        when(userClient.getUserIdByUsername("alice")).thenReturn(55L);

        var entity = resource.updateCursor("session-2", request);

        assertThat(entity.getBody()).contains("Cursor updated successfully");
        verify(collabService).updateCursor("session-2", 55, 15, 3);
    }

    @Test
    void processEditBroadcastsOnlyWhenLockAcquired() {
        RecordingMessageChannel channel = new RecordingMessageChannel();
        SimpMessagingTemplate messagingTemplate = new SimpMessagingTemplate(channel);
        CollabMessageController controller = new CollabMessageController(
                messagingTemplate, fileLockService, collabDocumentService, collabService);
        EditBatchRequest request = new EditBatchRequest();
        request.setUserId(8);
        request.setContent("abc");
        when(collabDocumentService.applyEdit("s1", request)).thenReturn(DocumentSyncMessage.builder()
                .sessionId("s1")
                .revision(1)
                .content("abc")
                .userId(8)
                .build());

        controller.processEdit("s1", request);

        assertThat(channel.sentCount()).isEqualTo(2);
        assertThat(channel.destinations()).containsExactly(
                "/topic/session/s1/document",
                "/topic/session/s1/edit");
        verify(collabService).touchSession("s1");
    }

    @Test
    void processEditSkipsWhenMissingUserId() {
        RecordingMessageChannel channel = new RecordingMessageChannel();
        SimpMessagingTemplate messagingTemplate = new SimpMessagingTemplate(channel);
        CollabMessageController controller = new CollabMessageController(
                messagingTemplate, fileLockService, collabDocumentService, collabService);
        EditBatchRequest request = new EditBatchRequest();

        controller.processEdit("s1", request);

        assertThat(channel.sentCount()).isZero();
        verify(collabDocumentService, never()).applyEdit(any(), any());
    }

    @Test
    void requestAndReleaseLockDelegateToService() {
        RecordingMessageChannel channel = new RecordingMessageChannel();
        SimpMessagingTemplate messagingTemplate = new SimpMessagingTemplate(channel);
        CollabMessageController controller = new CollabMessageController(
                messagingTemplate, fileLockService, collabDocumentService, collabService);
        when(fileLockService.acquireLock("s1", 5)).thenReturn(true);

        controller.requestLock("s1", Map.of("userId", 5));
        controller.releaseLock("s1", Map.of("userId", 5));

        verify(fileLockService).acquireLock("s1", 5);
        verify(fileLockService).releaseLock("s1", 5);
    }

    @Test
    void pingBroadcastsPongPayload() {
        RecordingMessageChannel channel = new RecordingMessageChannel();
        SimpMessagingTemplate messagingTemplate = new SimpMessagingTemplate(channel);
        CollabMessageController controller = new CollabMessageController(
                messagingTemplate, fileLockService, collabDocumentService, collabService);

        controller.ping("s1", Map.of());

        assertThat(channel.lastDestination()).isEqualTo("/topic/session/s1/pong");
    }

    @Test
    void feignInterceptorAddsAuthorizationHeaderWhenTokenExists() {
        FeignAuthInterceptor interceptor = new FeignAuthInterceptor();
        RequestTemplate template = new RequestTemplate();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("alice", "Bearer 123", List.of()));

        interceptor.apply(template);

        assertThat(template.headers()).containsKey("Authorization");
        assertThat(template.headers().get("Authorization")).containsExactly("Bearer 123");
    }

    @Test
    void feignInterceptorSkipsWhenCredentialsAreNotString() {
        FeignAuthInterceptor interceptor = new FeignAuthInterceptor();
        RequestTemplate template = new RequestTemplate();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("alice", 42, List.of()));

        interceptor.apply(template);

        assertThat(template.headers()).doesNotContainKey("Authorization");
    }

    @Test
    void userContextFilterSetsAuthenticationFromHeaders() throws Exception {
        UserContextFilter filter = new UserContextFilter();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Username", "alice");
        request.addHeader("X-Role", "developer");
        request.addHeader("Authorization", "Bearer 123");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (req, res) -> { };

        filter.doFilter(request, response, chain);

        var authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authentication).isNotNull();
        assertThat(authentication.getName()).isEqualTo("alice");
        assertThat(authentication.getAuthorities()).extracting("authority").containsExactly("ROLE_DEVELOPER");
    }

    @Test
    void userContextFilterClearsAuthenticationWhenHeadersMissing() throws Exception {
        UserContextFilter filter = new UserContextFilter();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("alice", "Bearer 123", List.of()));
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (req, res) -> { };

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void dtoBuildersKeepDefaultValues() {
        ParticipantJoinedMessage joined = ParticipantJoinedMessage.builder().build();
        ParticipantLeftMessage left = ParticipantLeftMessage.builder().build();
        SessionEndedMessage ended = SessionEndedMessage.builder().build();

        assertThat(joined.getEventType()).isEqualTo("participant_joined");
        assertThat(left.getEventType()).isEqualTo("participant_left");
        assertThat(ended.getEventType()).isEqualTo("session_ended");
        assertThat(ended.getMessage()).contains("ended by the host");
    }

    private static final class RecordingMessageChannel implements MessageChannel {
        private final java.util.ArrayList<Message<?>> sentMessages = new java.util.ArrayList<>();

        @Override
        public boolean send(Message<?> message) {
            sentMessages.add(message);
            return true;
        }

        @Override
        public boolean send(Message<?> message, long timeout) {
            return send(message);
        }

        int sentCount() {
            return sentMessages.size();
        }

        String lastDestination() {
            if (sentMessages.isEmpty()) {
                return null;
            }
            Message<?> lastMessage = sentMessages.get(sentMessages.size() - 1);
            Object destination = lastMessage.getHeaders().get(SimpMessageHeaderAccessor.DESTINATION_HEADER);
            return destination == null ? null : destination.toString();
        }

        java.util.List<String> destinations() {
            return sentMessages.stream().map(message -> {
                Object destination = message.getHeaders().get(SimpMessageHeaderAccessor.DESTINATION_HEADER);
                return destination == null ? null : destination.toString();
            }).toList();
        }
    }
}
