package com.codesync.project.service.implementation;

import com.codesync.project.dto.MetricPointDto;
import com.codesync.project.dto.ProjectAnalyticsDto;
import com.codesync.project.dto.ProjectPlatformAnalyticsDto;
import com.codesync.project.entity.Project;
import com.codesync.project.entity.ProjectMember;
import com.codesync.project.repository.ProjectMemberRepository;
import com.codesync.project.repository.ProjectRepository;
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
public class ProjectAnalyticsService {

    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("MMM yyyy");

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;

    public ProjectAnalyticsDto getUserAnalytics(Integer userId) {
        List<Project> ownedProjects = projectRepository.findByOwnerId(userId);
        List<ProjectMember> memberships = projectMemberRepository.findByUserId(userId);

        long totalStars = ownedProjects.stream().map(Project::getStarCount).filter(java.util.Objects::nonNull).mapToLong(Integer::longValue).sum();
        long totalForks = ownedProjects.stream().map(Project::getForkCount).filter(java.util.Objects::nonNull).mapToLong(Integer::longValue).sum();
        long archivedProjects = ownedProjects.stream().filter(project -> Boolean.TRUE.equals(project.getIsArchived())).count();
        long publicProjects = ownedProjects.stream().filter(project -> "PUBLIC".equalsIgnoreCase(project.getVisibility())).count();

        return ProjectAnalyticsDto.builder()
                .userId(userId)
                .ownedProjects(ownedProjects.size())
                .memberProjects(memberships.size())
                .archivedProjects(archivedProjects)
                .publicProjects(publicProjects)
                .totalStars(totalStars)
                .totalForks(totalForks)
                .contributionScore(ownedProjects.size() + memberships.size() + totalStars + totalForks)
                .activity(buildActivity(ownedProjects))
                .build();
    }

    public ProjectPlatformAnalyticsDto getPlatformAnalytics() {
        List<Project> allProjects = projectRepository.findAll();
        long totalStars = allProjects.stream().map(Project::getStarCount).filter(java.util.Objects::nonNull).mapToLong(Integer::longValue).sum();
        long totalForks = allProjects.stream().map(Project::getForkCount).filter(java.util.Objects::nonNull).mapToLong(Integer::longValue).sum();

        return ProjectPlatformAnalyticsDto.builder()
                .totalProjects(allProjects.size())
                .activeProjects(projectRepository.countByIsArchivedFalse())
                .archivedProjects(projectRepository.findByIsArchived(Boolean.TRUE).size())
                .publicProjects(projectRepository.countByVisibility("PUBLIC"))
                .totalStars(totalStars)
                .totalForks(totalForks)
                .activity(buildActivity(allProjects))
                .build();
    }

    private List<MetricPointDto> buildActivity(List<Project> projects) {
        Map<YearMonth, Long> counts = new TreeMap<>();
        projects.stream()
                .map(Project::getCreatedAt)
                .filter(java.util.Objects::nonNull)
                .forEach(createdAt -> counts.merge(YearMonth.from(createdAt), 1L, Long::sum));

        if (counts.isEmpty()) {
            YearMonth current = YearMonth.from(LocalDateTime.now());
            List<MetricPointDto> points = new ArrayList<>();
            for (int i = 5; i >= 0; i--) {
                YearMonth month = current.minusMonths(i);
                points.add(MetricPointDto.builder().label(month.format(MONTH_FORMAT)).value(0).build());
            }
            return points;
        }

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
