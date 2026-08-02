package com.codesync.auth.service.implementation;

import com.codesync.auth.dto.AdminDashboardDto;
import com.codesync.auth.dto.AdminUserSummaryDto;
import com.codesync.auth.dto.CollabAnalyticsDto;
import com.codesync.auth.dto.CollabPlatformAnalyticsDto;
import com.codesync.auth.dto.DeveloperAnalyticsDto;
import com.codesync.auth.dto.ExecutionAnalyticsDto;
import com.codesync.auth.dto.ExecutionPlatformAnalyticsDto;
import com.codesync.auth.dto.MetricPointDto;
import com.codesync.auth.dto.ProjectAnalyticsDto;
import com.codesync.auth.dto.ProjectPlatformAnalyticsDto;
import com.codesync.auth.entity.User;
import com.codesync.auth.feign.CollabAnalyticsClient;
import com.codesync.auth.feign.ExecutionAnalyticsClient;
import com.codesync.auth.feign.ProjectAnalyticsClient;
import com.codesync.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("MMM yyyy");
    private static final String SUPER_ADMIN_USERNAME = "keshav";
    private final UserRepository userRepository;
    private final ProjectAnalyticsClient projectAnalyticsClient;
    private final CollabAnalyticsClient collabAnalyticsClient;
    private final ExecutionAnalyticsClient executionAnalyticsClient;

    public DeveloperAnalyticsDto getDeveloperAnalytics(Integer userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        ProjectAnalyticsDto projectAnalytics = projectAnalyticsClient.getUserAnalytics(userId);
        CollabAnalyticsDto collabAnalytics = collabAnalyticsClient.getUserAnalytics(userId);
        ExecutionAnalyticsDto executionAnalytics = executionAnalyticsClient.getUserAnalytics(userId);

        return DeveloperAnalyticsDto.builder()
                .user(toSummary(user))
                .projectAnalytics(projectAnalytics)
                .collabAnalytics(collabAnalytics)
                .executionAnalytics(executionAnalytics)
                .totalContributionScore(
                        safe(projectAnalytics.getContributionScore())
                                + safe(collabAnalytics.getContributionScore())
                                + safe(executionAnalytics.getContributionScore()))
                .build();
    }

    public AdminDashboardDto getAdminDashboard() {
        List<User> users = userRepository.findAll().stream()
                .sorted(Comparator.comparing(User::getCreateAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        ProjectPlatformAnalyticsDto projectPlatform = projectAnalyticsClient.getPlatformAnalytics();
        CollabPlatformAnalyticsDto collabPlatform = collabAnalyticsClient.getPlatformAnalytics();
        ExecutionPlatformAnalyticsDto executionPlatform = executionAnalyticsClient.getPlatformAnalytics();

        List<DeveloperAnalyticsDto> developers = users.stream()
                .filter(user -> "DEVELOPER".equalsIgnoreCase(resolveRole(user)))
                .filter(user -> Boolean.TRUE.equals(user.getIsActive()))
                .map(User::getUserId)
                .map(this::getDeveloperAnalytics)
                .sorted(Comparator.comparingLong(DeveloperAnalyticsDto::getTotalContributionScore).reversed())
                .toList();

        return AdminDashboardDto.builder()
                .totalUsers(users.size())
                .activeUsers(userRepository.countByIsActiveTrue())
                .adminUsers(users.stream().filter(user -> "ADMIN".equalsIgnoreCase(resolveRole(user))
                        || "SUPER_ADMIN".equalsIgnoreCase(resolveRole(user))).count())
                .developerUsers(userRepository.countByRoleIgnoreCase("DEVELOPER"))
                .totalProjects(projectPlatform.getTotalProjects())
                .activeProjects(projectPlatform.getActiveProjects())
                .totalRuns(executionPlatform.getTotalRuns())
                .successfulRuns(executionPlatform.getSuccessfulRuns())
                .totalRevenue(executionPlatform.getTotalRevenue() == null ? BigDecimal.ZERO : executionPlatform.getTotalRevenue())
                .signupTrend(buildSignupTrend(users))
                .runTrend(executionPlatform.getActivity())
                .developers(developers)
                .build();
    }

    private List<MetricPointDto> buildSignupTrend(List<User> users) {
        Map<YearMonth, Long> counts = new TreeMap<>();
        users.stream()
                .filter(user -> user.getCreateAt() != null)
                .forEach(user -> counts.merge(YearMonth.from(user.getCreateAt()), 1L, Long::sum));

        if (counts.isEmpty()) {
            return List.of();
        }

        YearMonth current = counts.keySet().stream().max(Comparator.naturalOrder()).orElse(YearMonth.now());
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

    private AdminUserSummaryDto toSummary(User user) {
        return new AdminUserSummaryDto(
                user.getUserId(),
                user.getUserName(),
                user.getEmail(),
                user.getFullName(),
                resolveRole(user),
                user.getIsActive(),
                user.getProvider(),
                user.getCreateAt());
    }

    private long safe(Long value) {
        return value == null ? 0L : value;
    }

    private String resolveRole(User user) {
        if (user.getUserName() != null && user.getUserName().equalsIgnoreCase(SUPER_ADMIN_USERNAME)) {
            return "SUPER_ADMIN";
        }
        return user.getRole();
    }
}
