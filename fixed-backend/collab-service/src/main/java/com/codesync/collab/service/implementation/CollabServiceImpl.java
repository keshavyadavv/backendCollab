package com.codesync.collab.service.implementation;

import com.codesync.collab.dto.CreateCollabSessionRequest;
import com.codesync.collab.dto.CreateCollabSessionResponse;
import com.codesync.collab.dto.NotificationRequestDto;
import com.codesync.collab.dto.ParticipantJoinedMessage;
import com.codesync.collab.dto.ParticipantLeftMessage;
import com.codesync.collab.dto.ParticipantSummary;
import com.codesync.collab.dto.SessionInviteRequest;
import com.codesync.collab.dto.SessionEndedMessage;
import com.codesync.collab.dto.UserProfileSummary;
import com.codesync.collab.entity.CollabSession;
import com.codesync.collab.entity.Participant;
import com.codesync.collab.exception.ResourceNotFoundException;
import com.codesync.collab.feignclient.NotificationClient;
import com.codesync.collab.feignclient.UserClient;
import com.codesync.collab.repository.CollabRepository;
import com.codesync.collab.repository.ParticipantRepository;
import com.codesync.collab.service.CollabService;
import com.codesync.collab.service.CollabDocumentService;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.modelmapper.ModelMapper;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@AllArgsConstructor
public class CollabServiceImpl implements CollabService {

    private final CollabRepository collabRepository;
    private final UserClient userClient;
    private final NotificationClient notificationClient;
    private final ModelMapper modelMapper;
    private final SimpMessagingTemplate messagingTemplate;
    private final ParticipantRepository participantRepository;
    private final CollabDocumentService collabDocumentService;

    private static final List<String> AVAILABLE_COLORS = Arrays.asList(
            "#FF5733", "#33FF57", "#3357FF", "#FF33A1", "#A133FF",
            "#33FFF5", "#FFBD33", "#8A2BE2", "#FF8C00", "#00CED1"
    );

    @Override
    public CreateCollabSessionResponse createSession(CreateCollabSessionRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new RuntimeException("User is not authenticated. Please login first.");
        }
        String username = authentication.getName();
        Long userId = userClient.getUserIdByUsername(username);

        CollabSession session = new CollabSession();
        session.setSessionId(UUID.randomUUID().toString());
        session.setProjectId(request.getProjectId());
        session.setFileId(request.getFileId());
        session.setOwnerId(userId.intValue());
        session.setLanguage(request.getLanguage());
        session.setCreatedAt(LocalDateTime.now());
        session.setLastActivityAt(LocalDateTime.now());
        session.setStatus("ACTIVE");
        session.setMaxParticipants(request.getMaxParticipants() != null ? request.getMaxParticipants() : 10);
        session.setIsPasswordProtected(request.getIsPasswordProtected());
        session.setSessionPassword(Boolean.TRUE.equals(request.getIsPasswordProtected())
                ? request.getSessionPassword() : null);

        CollabSession saved = collabRepository.save(session);
        log.info("Created collab session {} for project {}", saved.getSessionId(), saved.getProjectId());
        return modelMapper.map(saved, CreateCollabSessionResponse.class);
    }

    @Override
    public Optional<CreateCollabSessionResponse> getSessionById(String sessionId) {
        return collabRepository.findById(sessionId)
                .map(session -> modelMapper.map(session, CreateCollabSessionResponse.class));
    }

    @Override
    public List<CreateCollabSessionResponse> getSessionsByProject(Integer projectId) {
        return collabRepository.findByProjectId(projectId).stream()
                .map(session -> modelMapper.map(session, CreateCollabSessionResponse.class))
                .toList();
    }

    @Override
    @Transactional
    public Participant joinSession(String sessionId, Integer userId, String role, String password) {
        CollabSession session = collabRepository.findById(sessionId)
                .orElseThrow(() -> new RuntimeException("Session not found with id: " + sessionId));

        if (!"ACTIVE".equals(session.getStatus())) {
            throw new RuntimeException("Session has already ended");
        }
        if (Boolean.TRUE.equals(session.getIsPasswordProtected())) {
            if (password == null || !password.equals(session.getSessionPassword())) {
                throw new RuntimeException("Incorrect password");
            }
        }
        boolean alreadyJoined = session.getParticipants().stream()
                .anyMatch(p -> p.getUserId().equals(userId));
        if (alreadyJoined) {
            throw new RuntimeException("User is already in the session");
        }
        int maxP = session.getMaxParticipants() != null ? session.getMaxParticipants() : 10;
        if (session.getParticipants().size() >= maxP) {
            throw new RuntimeException("Session is full");
        }

        String color = assignUniqueColor(session);
        Participant participant = new Participant();
        participant.setSession(session);
        participant.setUserId(userId);
        participant.setRole(role != null ? role.toUpperCase() : "EDITOR");
        participant.setJoinedAt(LocalDateTime.now());
        participant.setCursorLine(0);
        participant.setCursorCol(0);
        participant.setColor(color);

        session.getParticipants().add(participant);
        session.setLastActivityAt(LocalDateTime.now());
        Participant saved = participantRepository.save(participant);
        collabRepository.save(session);
        UserProfileSummary profile = resolveUserProfile(userId);

        ParticipantSummary summary = ParticipantSummary.builder()
                .userId(participant.getUserId())
                .userName(profile != null ? profile.getUserName() : null)
                .fullName(profile != null ? profile.getFullName() : null)
                .role(participant.getRole())
                .color(participant.getColor())
                .cursorLine(0)
                .cursorCol(0)
                .joinedAt(participant.getJoinedAt())
                .build();

        ParticipantJoinedMessage message = ParticipantJoinedMessage.builder()
                .sessionId(sessionId).participant(summary)
                .currentParticipantCount(session.getParticipants().size()).build();

        messagingTemplate.convertAndSend("/topic/session/" + sessionId + "/participants", message);
        notifyUsers(
                session,
                userId,
                "PARTICIPANT_JOINED",
                sessionId,
                "User #" + userId + " joined collaboration session " + sessionId,
                buildSessionDeepLink(session)
        );
        log.info("User {} joined session {}", userId, sessionId);
        return saved;
    }

    @Override
    @Transactional
    public void leaveSession(String sessionId, Integer userId) {
        CollabSession session = collabRepository.findById(sessionId)
                .orElseThrow(() -> new RuntimeException("Session not found with id: " + sessionId));

        Participant participant = session.getParticipants().stream()
                .filter(p -> p.getUserId().equals(userId))
                .findFirst()
                .orElseThrow(() -> new RuntimeException("Participant not found in session"));

        participant.setLeftAt(LocalDateTime.now());
        session.getParticipants().remove(participant);
        session.setLastActivityAt(LocalDateTime.now());
        collabRepository.save(session);
        participantRepository.delete(participant);

        ParticipantLeftMessage leftMessage = ParticipantLeftMessage.builder()
                .sessionId(sessionId).userId(userId)
                .currentParticipantCount(session.getParticipants().size()).build();

        messagingTemplate.convertAndSend("/topic/session/" + sessionId + "/participants", leftMessage);
        notifyUsers(
                session,
                userId,
                "PARTICIPANT_LEFT",
                sessionId,
                "User #" + userId + " left collaboration session " + sessionId,
                buildSessionDeepLink(session)
        );
        log.info("User {} left session {}", userId, sessionId);
    }

    @Override
    @Transactional
    public void endSession(String sessionId, Integer ownerId) {
        CollabSession session = collabRepository.findById(sessionId)
                .orElseThrow(() -> new RuntimeException("Session not found with id: " + sessionId));

        if (!session.getOwnerId().equals(ownerId)) {
            throw new RuntimeException("Only the session owner can end the session");
        }
        if ("ENDED".equals(session.getStatus())) return;

        session.setStatus("ENDED");
        session.setEndedAt(LocalDateTime.now());
        session.getParticipants().forEach(p -> {
            if (p.getLeftAt() == null) p.setLeftAt(LocalDateTime.now());
        });
        collabRepository.save(session);
        collabDocumentService.clearSessionState(sessionId);

        SessionEndedMessage endedMessage = SessionEndedMessage.builder()
                .sessionId(sessionId).endedByUserId(ownerId).build();
        messagingTemplate.convertAndSend("/topic/session/" + sessionId, endedMessage);
        log.info("Session {} ended by owner {}", sessionId, ownerId);
    }

    @Override
    @Transactional
    public List<ParticipantSummary> getParticipants(String sessionId) {
        CollabSession session = collabRepository.findById(sessionId)
                .orElseThrow(() -> new RuntimeException("Session not found with id: " + sessionId));
        Map<Integer, Participant> latestByUserId = new LinkedHashMap<>();
        session.getParticipants().stream()
                .filter(p -> p.getLeftAt() == null)
                .sorted(Comparator.comparing(
                        Participant::getJoinedAt,
                        Comparator.nullsLast(Comparator.naturalOrder())
                ))
                .forEach(p -> latestByUserId.put(p.getUserId(), p));

        Map<Integer, UserProfileSummary> profilesByUserId = latestByUserId.keySet().stream()
                .map(this::resolveUserProfile)
                .filter(Objects::nonNull)
                .collect(Collectors.toMap(
                        UserProfileSummary::getUserId,
                        Function.identity(),
                        (left, right) -> left,
                        LinkedHashMap::new
                ));

        return latestByUserId.values().stream()
                .map(p -> {
                    UserProfileSummary profile = profilesByUserId.get(p.getUserId());
                    return ParticipantSummary.builder()
                            .userId(p.getUserId())
                            .userName(profile != null ? profile.getUserName() : null)
                            .fullName(profile != null ? profile.getFullName() : null)
                            .role(p.getRole())
                            .color(p.getColor())
                            .cursorLine(p.getCursorLine())
                            .cursorCol(p.getCursorCol())
                            .joinedAt(p.getJoinedAt())
                            .build();
                })
                .toList();
    }

    private UserProfileSummary resolveUserProfile(Integer userId) {
        if (userId == null) {
            return null;
        }
        try {
            return userClient.getProfile(userId);
        } catch (Exception ex) {
            log.debug("Could not resolve profile for participant {}", userId, ex);
            return null;
        }
    }

    @Override
    public void updateCursor(String sessionId, Integer userId, int line, int col) {
        Participant participant = participantRepository.findBySession_SessionIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Participant not found"));
        participant.setCursorLine(line);
        participant.setCursorCol(col);
        participantRepository.save(participant);
        touchSession(sessionId);
        messagingTemplate.convertAndSend("/topic/session/" + sessionId + "/cursor",
                "User " + userId + " moved cursor to line " + line + ", col " + col);
    }

    @Override
    public void inviteParticipant(String sessionId, Integer actorId, SessionInviteRequest request) {
        CollabSession session = collabRepository.findById(sessionId)
                .orElseThrow(() -> new RuntimeException("Session not found with id: " + sessionId));

        if (!"ACTIVE".equalsIgnoreCase(session.getStatus())) {
            throw new RuntimeException("Session has already ended");
        }
        if (!Objects.equals(session.getOwnerId(), actorId)) {
            throw new RuntimeException("Only the session owner can send invites");
        }
        if (Objects.equals(actorId, request.getRecipientId())) {
            throw new RuntimeException("You cannot invite yourself");
        }
        touchSession(sessionId);

        NotificationRequestDto notification = new NotificationRequestDto();
        notification.setActorId(actorId);
        notification.setRecipientId(request.getRecipientId());
        notification.setRelatedId(sessionId);
        notification.setType("SESSION_INVITE");
        notification.setMessage(
                request.getMessage() != null && !request.getMessage().isBlank()
                        ? request.getMessage().trim()
                        : "User #" + actorId + " invited you to join collaboration session " + sessionId
        );
        notification.setDeepLinkUrl(buildSessionDeepLink(session));

        try {
            notificationClient.createNotification(notification);
            log.info("Session invite sent for session {} from {} to {}", sessionId, actorId, request.getRecipientId());
        } catch (Exception ex) {
            log.warn("Failed to send session invite notification for session {}: {}", sessionId, ex.getMessage());
            throw new RuntimeException("Could not send session invite right now. Please try again.");
        }
    }

    private String assignUniqueColor(CollabSession session) {
        Set<String> usedColors = new HashSet<>();
        session.getParticipants().forEach(p -> usedColors.add(p.getColor()));
        for (String color : AVAILABLE_COLORS) {
            if (!usedColors.contains(color)) return color;
        }
        return String.format("#%06X", new Random().nextInt(0xFFFFFF));
    }

    private void notifyUsers(CollabSession session,
                             Integer actorId,
                             String type,
                             String relatedId,
                             String message,
                             String deepLinkUrl) {
        Set<Integer> recipients = new LinkedHashSet<>();
        if (session.getOwnerId() != null && !Objects.equals(session.getOwnerId(), actorId)) {
            recipients.add(session.getOwnerId());
        }
        session.getParticipants().stream()
                .map(Participant::getUserId)
                .filter(Objects::nonNull)
                .filter(userId -> !Objects.equals(userId, actorId))
                .forEach(recipients::add);

        recipients.forEach(recipientId -> {
            NotificationRequestDto notification = new NotificationRequestDto();
            notification.setActorId(actorId);
            notification.setRecipientId(recipientId);
            notification.setRelatedId(relatedId);
            notification.setType(type);
            notification.setMessage(message);
            notification.setDeepLinkUrl(deepLinkUrl);
            try {
                notificationClient.createNotification(notification);
            } catch (Exception ex) {
                log.warn("Failed to send {} notification to user {}: {}", type, recipientId, ex.getMessage());
            }
        });
    }

    private String buildSessionDeepLink(CollabSession session) {
        return "/collab?session=" + session.getSessionId() + "&file=" + session.getFileId();
    }

    @Override
    public void touchSession(String sessionId) {
        CollabSession session = collabRepository.findById(sessionId)
                .orElseThrow(() -> new RuntimeException("Session not found with id: " + sessionId));
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime previous = session.getLastActivityAt();
        if (previous == null || previous.isBefore(now.minusSeconds(15))) {
            session.setLastActivityAt(now);
            collabRepository.save(session);
        }
    }
}
