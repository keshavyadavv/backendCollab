package com.codesync.project.service.implementation;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.modelmapper.ModelMapper;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import com.codesync.project.dto.CreateProjectDto;
import com.codesync.project.dto.CreateProjectResponseDto;
import com.codesync.project.dto.InviteMemberRequestDto;
import com.codesync.project.dto.NotificationRequestDto;
import com.codesync.project.dto.ProjectInviteResponseDto;
import com.codesync.project.dto.ProjectMemberResponseDto;
import com.codesync.project.entity.Project;
import com.codesync.project.entity.ProjectInvite;
import com.codesync.project.entity.ProjectMember;
import com.codesync.project.feignclient.NotificationClient;
import com.codesync.project.feignclient.UserClient;
import com.codesync.project.repository.ProjectInviteRepository;
import com.codesync.project.repository.ProjectMemberRepository;
import com.codesync.project.repository.ProjectRepository;
import com.codesync.project.service.ProjectService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ProjectServiceImplementation implements ProjectService {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final ProjectInviteRepository projectInviteRepository;
    private final UserClient userClient;
    private final NotificationClient notificationClient;
    private final ModelMapper modelMapper;

    @Override
    public CreateProjectResponseDto createProject(CreateProjectDto dto) {
        ensureDeveloperOrAdminRole();
        String username = getCurrentUsername();
        Integer ownerId = getCurrentUserId();

        Project project = modelMapper.map(dto, Project.class);
        project.setVisibility(normalizeVisibility(dto.getVisibility()));
        project.setOwnerId(ownerId);
        project.setIsArchived(false);
        project.setStarCount(0);
        project.setForkCount(0);
        project.setCreatedAt(LocalDateTime.now());
        project.setUpdatedAt(LocalDateTime.now());

        Project savedProject = projectRepository.save(project);
        addMember(savedProject.getProjectId(), ownerId, username, "OWNER");
        return toResponse(savedProject);
    }

    @Override
    public CreateProjectResponseDto getProjectById(Integer id) {
        Project project = getProjectOrThrow(id);
        ensureCanAccessProject(project);
        return toResponse(project);
    }

    @Override
    public CreateProjectResponseDto getPublicProjectById(Integer id) {
        Project project = getProjectOrThrow(id);
        if (!isPublicVisible(project)) {
            throw new RuntimeException("Public project not found with id: " + id);
        }
        return toResponse(project);
    }

    @Override
    public List<CreateProjectResponseDto> getProjectsByOwner(Integer ownerId) {
        ensureAdminOrOwner(ownerId);
        return projectRepository.findByOwnerId(ownerId)
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    public List<CreateProjectResponseDto> getPublicProjects() {
        return projectRepository.findByVisibility("PUBLIC")
                .stream()
                .filter(this::isPublicVisible)
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    public List<CreateProjectResponseDto> searchPublicProjects(String keyword) {
        return searchVisibleProjects(keyword, true);
    }

    @Override
    public List<CreateProjectResponseDto> searchProjects(String keyword) {
        return searchVisibleProjects(keyword, false);
    }

    @Override
    public CreateProjectResponseDto updateProject(Integer id, CreateProjectDto dto) {
        ensureDeveloperOrAdminRole();
        Project existingProject = getProjectOrThrow(id);
        ensureProjectOwner(existingProject);

        existingProject.setName(dto.getName());
        existingProject.setDescription(dto.getDescription());
        existingProject.setVisibility(normalizeVisibility(dto.getVisibility()));
        existingProject.setLanguage(dto.getLanguage());
        existingProject.setUpdatedAt(LocalDateTime.now());

        return toResponse(projectRepository.save(existingProject));
    }

    @Override
    public void archiveProject(Integer id) {
        ensureDeveloperOrAdminRole();
        Project project = getProjectOrThrow(id);
        ensureProjectOwner(project);
        project.setIsArchived(true);
        project.setUpdatedAt(LocalDateTime.now());
        projectRepository.save(project);
    }

    @Override
    public void deleteProject(Integer id) {
        ensureDeveloperOrAdminRole();
        Project project = getProjectOrThrow(id);
        ensureProjectOwner(project);

        projectMemberRepository.findByProjectId(id).forEach(projectMemberRepository::delete);
        projectInviteRepository.findByProjectId(id).forEach(projectInviteRepository::delete);
        projectRepository.delete(project);
    }

    @Override
    public CreateProjectResponseDto forkProject(Integer id, Long newOwnerId) {
        ensureDeveloperOrAdminRole();
        Project original = getProjectOrThrow(id);
        ensureCanAccessProject(original);

        if (Boolean.TRUE.equals(original.getIsArchived())) {
            throw new RuntimeException("Cannot fork an archived project");
        }

        Integer currentUserId = getCurrentUserId();
        if (!Objects.equals(newOwnerId.intValue(), currentUserId)) {
            throw new RuntimeException("Fork owner must match the signed-in developer");
        }

        Project forked = new Project();
        forked.setOwnerId(currentUserId);
        forked.setName(original.getName() + " (Fork)");
        forked.setDescription(original.getDescription());
        forked.setLanguage(original.getLanguage());
        forked.setVisibility(original.getVisibility());
        forked.setTemplateId(original.getProjectId());
        forked.setIsArchived(false);
        forked.setStarCount(0);
        forked.setForkCount(0);
        forked.setCreatedAt(LocalDateTime.now());
        forked.setUpdatedAt(LocalDateTime.now());

        Project savedFork = projectRepository.save(forked);
        addMember(savedFork.getProjectId(), currentUserId, getCurrentUsername(), "OWNER");

        original.setForkCount(original.getForkCount() + 1);
        projectRepository.save(original);
        sendForkNotification(original, savedFork, currentUserId);

        return toResponse(savedFork);
    }

    @Override
    public void starProject(Integer id) {
        ensureDeveloperOrAdminRole();
        Project project = getProjectOrThrow(id);
        ensureCanAccessProject(project);

        if (Boolean.TRUE.equals(project.getIsArchived())) {
            throw new RuntimeException("Cannot star an archived project");
        }

        project.setStarCount(project.getStarCount() + 1);
        project.setUpdatedAt(LocalDateTime.now());
        projectRepository.save(project);
    }

    @Override
    public List<CreateProjectResponseDto> getProjectsByLanguage(String language) {
        return projectRepository.findByLanguage(language)
                .stream()
                .filter(project -> isAuthenticatedUser() ? canAccessProject(project) : isPublicVisible(project))
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    public ProjectInviteResponseDto inviteMember(Integer projectId, InviteMemberRequestDto requestDto) {
        ensureDeveloperOrAdminRole();
        Project project = getProjectOrThrow(projectId);
        Integer actorId = getCurrentUserId();
        String actorUsername = getCurrentUsername();

        ensureProjectManager(projectId, actorId);

        Integer recipientUserId = resolveRecipientUserId(requestDto);
        String inviteRole = normalizeMemberRole(requestDto.getRole());

        if (projectMemberRepository.existsByProjectIdAndUserId(projectId, recipientUserId)) {
            throw new RuntimeException("User is already a member of this project");
        }

        projectInviteRepository.findByProjectIdAndRecipientUserIdAndStatus(projectId, recipientUserId, "PENDING")
                .ifPresent(invite -> {
                    throw new RuntimeException("A pending invite already exists for this user");
                });

        ProjectInvite invite = new ProjectInvite();
        invite.setProjectId(projectId);
        invite.setInvitedByUserId(actorId);
        invite.setInvitedByUserName(actorUsername);
        invite.setRecipientUserId(recipientUserId);
        invite.setRecipientUserName(requestDto.getUsername());
        invite.setRecipientEmail(requestDto.getEmail());
        invite.setRole(inviteRole);
        invite.setStatus("PENDING");
        invite.setCreatedAt(LocalDateTime.now());

        ProjectInvite savedInvite = projectInviteRepository.save(invite);
        sendInviteNotification(project, savedInvite);
        return modelMapper.map(savedInvite, ProjectInviteResponseDto.class);
    }

    @Override
    public ProjectInviteResponseDto acceptInvite(Long inviteId) {
        ensureDeveloperOrAdminRole();
        ProjectInvite invite = getInviteOrThrow(inviteId);
        Integer currentUserId = getCurrentUserId();

        if (!currentUserId.equals(invite.getRecipientUserId())) {
            throw new RuntimeException("You are not allowed to accept this invite");
        }
        if (!"PENDING".equalsIgnoreCase(invite.getStatus())) {
            throw new RuntimeException("Invite has already been processed");
        }

        invite.setStatus("ACCEPTED");
        invite.setRespondedAt(LocalDateTime.now());
        addMember(invite.getProjectId(), invite.getRecipientUserId(), getEffectiveRecipientUsername(invite), invite.getRole());
        ProjectInvite savedInvite = projectInviteRepository.save(invite);
        return modelMapper.map(savedInvite, ProjectInviteResponseDto.class);
    }

    @Override
    public ProjectInviteResponseDto declineInvite(Long inviteId) {
        ensureDeveloperOrAdminRole();
        ProjectInvite invite = getInviteOrThrow(inviteId);
        Integer currentUserId = getCurrentUserId();

        if (!currentUserId.equals(invite.getRecipientUserId())) {
            throw new RuntimeException("You are not allowed to decline this invite");
        }
        if (!"PENDING".equalsIgnoreCase(invite.getStatus())) {
            throw new RuntimeException("Invite has already been processed");
        }

        invite.setStatus("DECLINED");
        invite.setRespondedAt(LocalDateTime.now());
        ProjectInvite savedInvite = projectInviteRepository.save(invite);
        return modelMapper.map(savedInvite, ProjectInviteResponseDto.class);
    }

    @Override
    public List<ProjectMemberResponseDto> getProjectMembers(Integer projectId) {
        Project project = getProjectOrThrow(projectId);
        ensureCanAccessProject(project);
        return projectMemberRepository.findByProjectId(projectId)
                .stream()
                .map(member -> modelMapper.map(member, ProjectMemberResponseDto.class))
                .collect(Collectors.toList());
    }

    @Override
    public List<CreateProjectResponseDto> getProjectsByMember(Integer userId) {
        ensureAdminOrOwner(userId);

        Set<Integer> projectIds = new LinkedHashSet<>();
        projectRepository.findByOwnerId(userId).stream().map(Project::getProjectId).forEach(projectIds::add);
        projectMemberRepository.findByUserId(userId).stream().map(ProjectMember::getProjectId).forEach(projectIds::add);

        return projectIds.stream()
                .map(this::getProjectOrThrow)
                .filter(project -> !Boolean.TRUE.equals(project.getIsArchived()))
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    public void removeMember(Integer projectId, Integer userId) {
        ensureDeveloperOrAdminRole();
        ensureProjectManager(projectId, getCurrentUserId());
        ProjectMember member = projectMemberRepository.findByProjectIdAndUserId(projectId, userId)
                .orElseThrow(() -> new RuntimeException("Project member not found"));
        if ("OWNER".equalsIgnoreCase(member.getRole())) {
            throw new RuntimeException("Project owner cannot be removed");
        }
        projectMemberRepository.delete(member);
    }

    private List<CreateProjectResponseDto> searchVisibleProjects(String keyword, boolean publicOnly) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return List.of();
        }

        return projectRepository.findByNameContainingIgnoreCase(keyword.trim())
                .stream()
                .filter(project -> publicOnly ? isPublicVisible(project) : canAccessProject(project))
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    private void addMember(Integer projectId, Integer userId, String userName, String role) {
        if (projectMemberRepository.existsByProjectIdAndUserId(projectId, userId)) {
            return;
        }
        ProjectMember member = new ProjectMember();
        member.setProjectId(projectId);
        member.setUserId(userId);
        member.setUserName(userName);
        member.setRole(normalizeMemberRole(role));
        member.setJoinedAt(LocalDateTime.now());
        projectMemberRepository.save(member);
    }

    private void ensureProjectManager(Integer projectId, Integer currentUserId) {
        Project project = getProjectOrThrow(projectId);
        if (currentUserId.equals(project.getOwnerId())) {
            return;
        }

        ProjectMember member = projectMemberRepository.findByProjectIdAndUserId(projectId, currentUserId)
                .orElseThrow(() -> new RuntimeException("You are not a member of this project"));
        if (!Set.of("OWNER", "MAINTAINER").contains(member.getRole().toUpperCase())) {
            throw new RuntimeException("You do not have permission to manage project members");
        }
    }

    private Integer getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getDetails() instanceof Integer forwardedUserId) {
            return forwardedUserId;
        }
        String username = getCurrentUsername();
        Long userId = userClient.getUserIdByUsername(username);
        if (userId == null) {
            throw new RuntimeException("User not found with username: " + username);
        }
        return userId.intValue();
    }

    private String getCurrentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!isAuthenticatedUser()) {
            throw new RuntimeException("User is not authenticated. Please login first.");
        }
        return authentication.getName();
    }

    private Integer resolveRecipientUserId(InviteMemberRequestDto requestDto) {
        if (requestDto.getUsername() != null && !requestDto.getUsername().isBlank()) {
            Long userId = userClient.getUserIdByUsername(requestDto.getUsername().trim());
            if (userId != null) {
                return userId.intValue();
            }
        }
        if (requestDto.getEmail() != null && !requestDto.getEmail().isBlank()) {
            Long userId = userClient.getUserIdByEmail(requestDto.getEmail().trim());
            if (userId != null) {
                return userId.intValue();
            }
        }
        throw new RuntimeException("Could not resolve invite recipient from username/email");
    }

    private void sendInviteNotification(Project project, ProjectInvite invite) {
        NotificationRequestDto notification = new NotificationRequestDto();
        notification.setActorId(invite.getInvitedByUserId());
        notification.setRecipientId(invite.getRecipientUserId());
        notification.setRelatedId(String.valueOf(invite.getProjectId()));
        notification.setType("PROJECT_INVITE");
        notification.setMessage(invite.getInvitedByUserName() + " invited you to join " + project.getName()
                + " as " + invite.getRole());
        notification.setDeepLinkUrl("/projects/" + invite.getProjectId() + "/invites/" + invite.getInviteId());

        try {
            notificationClient.createNotification(notification);
        } catch (Exception ignored) {
            // Keep the invite flow usable even if notifications are temporarily unavailable.
        }
    }

    private void sendForkNotification(Project originalProject, Project forkedProject, Integer actorId) {
        if (originalProject == null || forkedProject == null || originalProject.getOwnerId() == null) {
            return;
        }
        if (Objects.equals(originalProject.getOwnerId(), actorId)) {
            return;
        }

        NotificationRequestDto notification = new NotificationRequestDto();
        notification.setActorId(actorId);
        notification.setRecipientId(originalProject.getOwnerId());
        notification.setRelatedId(String.valueOf(originalProject.getProjectId()));
        notification.setType("PROJECT_FORKED");
        notification.setMessage(getCurrentUsername() + " forked your project " + originalProject.getName());
        notification.setDeepLinkUrl("/projects/" + forkedProject.getProjectId());

        try {
            notificationClient.createNotification(notification);
        } catch (Exception ignored) {
            // Forking should still succeed even if notification service is unavailable.
        }
    }

    private void ensureDeveloperOrAdminRole() {
        if (!(hasAuthority("ROLE_DEVELOPER") || hasAuthority("ROLE_ADMIN") || hasAuthority("ROLE_SUPER_ADMIN"))) {
            throw new RuntimeException("Only developers or admins can perform this action.");
        }
    }

    private void ensureAdminOrOwner(Integer ownerId) {
        if (isAdmin()) {
            return;
        }
        if (!isAuthenticatedUser()) {
            throw new RuntimeException("Authentication is required for this action.");
        }
        if (!Objects.equals(getCurrentUserId(), ownerId)) {
            throw new RuntimeException("You are not allowed to access this user's projects.");
        }
    }

    private void ensureProjectOwner(Project project) {
        if (!Objects.equals(project.getOwnerId(), getCurrentUserId())) {
            throw new RuntimeException("Only the project owner can perform this action.");
        }
    }

    private void ensureCanAccessProject(Project project) {
        if (!canAccessProject(project)) {
            throw new RuntimeException("You are not allowed to access this project.");
        }
    }

    private boolean canAccessProject(Project project) {
        if (project == null || Boolean.TRUE.equals(project.getIsArchived())) {
            return false;
        }
        if (isAdmin()) {
            return true;
        }
        if ("PUBLIC".equalsIgnoreCase(project.getVisibility())) {
            return true;
        }
        if (!isAuthenticatedUser()) {
            return false;
        }
        Integer currentUserId = getCurrentUserId();
        return Objects.equals(project.getOwnerId(), currentUserId)
                || projectMemberRepository.existsByProjectIdAndUserId(project.getProjectId(), currentUserId);
    }

    private boolean isPublicVisible(Project project) {
        return project != null
                && !Boolean.TRUE.equals(project.getIsArchived())
                && "PUBLIC".equalsIgnoreCase(project.getVisibility());
    }

    private boolean isAuthenticatedUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken)
                && authentication.getAuthorities().stream().noneMatch(a -> "ROLE_ANONYMOUS".equals(a.getAuthority()));
    }

    private boolean isAdmin() {
        return hasAuthority("ROLE_ADMIN") || hasAuthority("ROLE_SUPER_ADMIN");
    }

    private boolean hasAuthority(String authority) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null
                && authentication.getAuthorities().stream().anyMatch(a -> authority.equalsIgnoreCase(a.getAuthority()));
    }

    private String normalizeMemberRole(String role) {
        if (role == null || role.isBlank()) {
            return "VIEWER";
        }
        return role.trim().toUpperCase();
    }

    private String normalizeVisibility(String visibility) {
        if (visibility == null || visibility.isBlank()) {
            return "PRIVATE";
        }
        return visibility.trim().toUpperCase();
    }

    private String getEffectiveRecipientUsername(ProjectInvite invite) {
        if (invite.getRecipientUserName() != null && !invite.getRecipientUserName().isBlank()) {
            return invite.getRecipientUserName();
        }
        return "user-" + invite.getRecipientUserId();
    }

    private Project getProjectOrThrow(Integer projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new RuntimeException("Project not found with id: " + projectId));
    }

    private ProjectInvite getInviteOrThrow(Long inviteId) {
        return projectInviteRepository.findById(inviteId)
                .orElseThrow(() -> new RuntimeException("Invite not found with id: " + inviteId));
    }

    private CreateProjectResponseDto toResponse(Project project) {
        return modelMapper.map(project, CreateProjectResponseDto.class);
    }
}
