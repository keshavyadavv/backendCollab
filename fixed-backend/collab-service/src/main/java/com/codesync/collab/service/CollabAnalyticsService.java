package com.codesync.collab.service;

import com.codesync.collab.dto.CollabAnalyticsDto;
import com.codesync.collab.dto.CollabPlatformAnalyticsDto;
import com.codesync.collab.dto.MetricPointDto;
import com.codesync.collab.entity.CollabSession;
import com.codesync.collab.entity.Participant;
import com.codesync.collab.repository.CollabRepository;
import com.codesync.collab.repository.ParticipantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
@RequiredArgsConstructor
public class CollabAnalyticsService {

    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("MMM yyyy");

    private final CollabRepository collabRepository;
    private final ParticipantRepository participantRepository;

    public CollabAnalyticsDto getUserAnalytics(Integer userId) {
        List<CollabSession> ownedSessions = collabRepository.findByOwnerId(userId);
        List<Participant> participations = participantRepository.findAll().stream()
                .filter(participant -> userId.equals(participant.getUserId()))
                .toList();
        long activeSessions = ownedSessions.stream().filter(session -> "ACTIVE".equalsIgnoreCase(session.getStatus())).count();

        return CollabAnalyticsDto.builder()
                .userId(userId)
                .sessionsOwned(ownedSessions.size())
                .sessionsJoined(participations.size())
                .activeSessions(activeSessions)
                .contributionScore(ownedSessions.size() + participations.size())
                .activity(buildActivity(ownedSessions, participations))
                .build();
    }

    public CollabPlatformAnalyticsDto getPlatformAnalytics() {
        List<CollabSession> sessions = collabRepository.findAll();
        List<Participant> participants = participantRepository.findAll();
        long activeSessions = sessions.stream().filter(session -> "ACTIVE".equalsIgnoreCase(session.getStatus())).count();

        return CollabPlatformAnalyticsDto.builder()
                .totalSessions(sessions.size())
                .activeSessions(activeSessions)
                .totalParticipants(participants.size())
                .activity(buildActivity(sessions, participants))
                .build();
    }

    private List<MetricPointDto> buildActivity(List<CollabSession> sessions, List<Participant> participants) {
        Map<YearMonth, Long> counts = new TreeMap<>();
        sessions.stream()
                .map(CollabSession::getCreatedAt)
                .filter(java.util.Objects::nonNull)
                .forEach(createdAt -> counts.merge(YearMonth.from(createdAt), 1L, Long::sum));
        participants.stream()
                .map(Participant::getJoinedAt)
                .filter(java.util.Objects::nonNull)
                .forEach(joinedAt -> counts.merge(YearMonth.from(joinedAt), 1L, Long::sum));

        YearMonth current = counts.keySet().stream().max(Comparator.naturalOrder()).orElse(YearMonth.from(LocalDateTime.now()));
        List<MetricPointDto> points = new ArrayList<>();
        for (int i = 5; i >= 0; i--) {
            YearMonth month = current.minusMonths(i);
            points.add(MetricPointDto.builder()
                    .label(month.format(MONTH_FORMAT))
                    .value(counts.getOrDefault(month, 0L))
                    .build());
        }
        return points;
    }
}
