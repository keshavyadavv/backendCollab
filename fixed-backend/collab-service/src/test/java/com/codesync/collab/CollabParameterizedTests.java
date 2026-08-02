package com.codesync.collab;

import com.codesync.collab.dto.CreateCollabSessionRequest;
import com.codesync.collab.entity.CollabSession;
import com.codesync.collab.entity.Participant;
import com.codesync.collab.feignclient.NotificationClient;
import com.codesync.collab.feignclient.UserClient;
import com.codesync.collab.repository.CollabRepository;
import com.codesync.collab.repository.ParticipantRepository;
import com.codesync.collab.service.CollabDocumentService;
import com.codesync.collab.service.implementation.CollabServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mockito;
import org.modelmapper.ModelMapper;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class CollabParameterizedTests {

    private static final MessageChannel ACCEPT_ALL_CHANNEL = new MessageChannel() {
        @Override
        public boolean send(Message<?> message) {
            return true;
        }

        @Override
        public boolean send(Message<?> message, long timeout) {
            return true;
        }
    };

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest(name = "create session case {0}")
    @MethodSource("createIndexes")
    void createSessionBuildsActiveSession(int index) {
        CollabRepository collabRepository = Mockito.mock(CollabRepository.class);
        UserClient userClient = Mockito.mock(UserClient.class);
        NotificationClient notificationClient = Mockito.mock(NotificationClient.class);
        ParticipantRepository participantRepository = Mockito.mock(ParticipantRepository.class);
        CollabDocumentService collabDocumentService = Mockito.mock(CollabDocumentService.class);
        CollabServiceImpl service = new CollabServiceImpl(
                collabRepository,
                userClient,
                notificationClient,
                new ModelMapper(),
                new SimpMessagingTemplate(ACCEPT_ALL_CHANNEL),
                participantRepository,
                collabDocumentService
        );

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("collab-user-" + index, null, java.util.List.of()));
        when(userClient.getUserIdByUsername("collab-user-" + index)).thenReturn((long) index);
        when(collabRepository.save(any(CollabSession.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CreateCollabSessionRequest request = new CreateCollabSessionRequest();
        request.setProjectId(index);
        request.setFileId(index * 10);
        request.setLanguage(index % 2 == 0 ? "Java" : "JavaScript");
        request.setMaxParticipants(5 + index);
        request.setIsPasswordProtected(index % 2 == 0);
        request.setSessionPassword(index % 2 == 0 ? "secret-" + index : null);

        var response = service.createSession(request);

        assertThat(response.getProjectId()).isEqualTo(index);
        assertThat(response.getFileId()).isEqualTo(index * 10);
        assertThat(response.getStatus()).isEqualTo("ACTIVE");
    }

    @ParameterizedTest(name = "join session case {0}")
    @MethodSource("joinIndexes")
    void joinSessionCreatesParticipantSummaryData(int index) {
        CollabRepository collabRepository = Mockito.mock(CollabRepository.class);
        ParticipantRepository participantRepository = Mockito.mock(ParticipantRepository.class);
        SimpMessagingTemplate messagingTemplate = new SimpMessagingTemplate(ACCEPT_ALL_CHANNEL);
        NotificationClient notificationClient = Mockito.mock(NotificationClient.class);
        CollabDocumentService collabDocumentService = Mockito.mock(CollabDocumentService.class);
        CollabServiceImpl service = new CollabServiceImpl(
                collabRepository,
                Mockito.mock(UserClient.class),
                notificationClient,
                new ModelMapper(),
                messagingTemplate,
                participantRepository,
                collabDocumentService
        );

        CollabSession session = new CollabSession();
        session.setSessionId("session-" + index);
        session.setStatus("ACTIVE");
        session.setIsPasswordProtected(false);
        session.setMaxParticipants(99);
        session.setParticipants(new ArrayList<>());
        when(collabRepository.findById("session-" + index)).thenReturn(Optional.of(session));
        when(participantRepository.save(any(Participant.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(collabRepository.save(session)).thenReturn(session);

        Participant participant = service.joinSession("session-" + index, index, index % 2 == 0 ? "viewer" : "editor", null);

        assertThat(participant.getUserId()).isEqualTo(index);
        assertThat(participant.getRole()).isIn("VIEWER", "EDITOR");
        assertThat(participant.getColor()).startsWith("#");
    }

    static Stream<Integer> createIndexes() {
        return IntStream.rangeClosed(1, 22).boxed();
    }

    static Stream<Integer> joinIndexes() {
        return IntStream.rangeClosed(1, 22).boxed();
    }
}
