package com.codesync.project;

import com.codesync.project.dto.CreateProjectDto;
import com.codesync.project.dto.CreateProjectResponseDto;
import com.codesync.project.dto.InviteMemberRequestDto;
import com.codesync.project.entity.ProjectInvite;
import com.codesync.project.entity.ProjectMember;
import com.codesync.project.entity.Project;
import com.codesync.project.feignclient.NotificationClient;
import com.codesync.project.feignclient.UserClient;
import com.codesync.project.repository.ProjectInviteRepository;
import com.codesync.project.repository.ProjectMemberRepository;
import com.codesync.project.repository.ProjectRepository;
import com.codesync.project.service.implementation.ProjectServiceImplementation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectServiceApplicationTests {

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private UserClient userClient;

    @Mock
    private ProjectMemberRepository projectMemberRepository;

    @Mock
    private ProjectInviteRepository projectInviteRepository;

    @Mock
    private NotificationClient notificationClient;

    private final ModelMapper modelMapper = new ModelMapper();

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createProjectUsesAuthenticatedUserAsOwner() {
        SecurityContextHolder.getContext().setAuthentication(
                developerAuth("keshav"));
        when(userClient.getUserIdByUsername("keshav")).thenReturn(22L);
        when(projectMemberRepository.existsByProjectIdAndUserId(100, 22)).thenReturn(false);
        when(projectRepository.save(any(Project.class))).thenAnswer(invocation -> {
            Project project = invocation.getArgument(0);
            project.setProjectId(100);
            return project;
        });
        ProjectServiceImplementation service =
                new ProjectServiceImplementation(projectRepository, projectMemberRepository, projectInviteRepository,
                        userClient, notificationClient, modelMapper);
        CreateProjectDto dto = new CreateProjectDto();
        dto.setName("Collab IDE");
        dto.setDescription("Shared editor");
        dto.setLanguage("Java");
        dto.setVisibility("public");

        CreateProjectResponseDto response = service.createProject(dto);

        assertThat(response.getProjectId()).isEqualTo(100);
        verify(projectRepository).save(any(Project.class));
    }

    @Test
    void createProjectThrowsWhenNoAuthenticationExists() {
        ProjectServiceImplementation service =
                new ProjectServiceImplementation(projectRepository, projectMemberRepository, projectInviteRepository,
                        userClient, notificationClient, modelMapper);
        CreateProjectDto dto = new CreateProjectDto();
        dto.setVisibility("PUBLIC");

        assertThatThrownBy(() -> service.createProject(dto))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Only developers can perform this action.");
    }

    @Test
    void starProjectIncrementsStarCount() {
        SecurityContextHolder.getContext().setAuthentication(developerAuth("dev"));
        Project project = new Project();
        project.setProjectId(7);
        project.setStarCount(2);
        project.setIsArchived(false);
        project.setVisibility("PUBLIC");
        when(projectRepository.findById(7)).thenReturn(Optional.of(project));
        when(projectRepository.save(project)).thenReturn(project);
        ProjectServiceImplementation service =
                new ProjectServiceImplementation(projectRepository, projectMemberRepository, projectInviteRepository,
                        userClient, notificationClient, modelMapper);

        service.starProject(7);

        assertThat(project.getStarCount()).isEqualTo(3);
        verify(projectRepository).save(project);
    }

    @Test
    void getProjectByIdThrowsWhenProjectDoesNotExist() {
        when(projectRepository.findById(404)).thenReturn(Optional.empty());
        ProjectServiceImplementation service =
                new ProjectServiceImplementation(projectRepository, projectMemberRepository, projectInviteRepository,
                        userClient, notificationClient, modelMapper);

        assertThatThrownBy(() -> service.getProjectById(404))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Project not found");
    }

    @Test
    void getPublicProjectsFiltersArchivedProjects() {
        Project active = new Project();
        active.setProjectId(1);
        active.setName("Active");
        active.setVisibility("PUBLIC");
        active.setIsArchived(false);
        Project archived = new Project();
        archived.setProjectId(2);
        archived.setName("Archived");
        archived.setVisibility("PUBLIC");
        archived.setIsArchived(true);
        when(projectRepository.findByVisibility("PUBLIC")).thenReturn(List.of(active, archived));
        ProjectServiceImplementation service =
                new ProjectServiceImplementation(projectRepository, projectMemberRepository, projectInviteRepository,
                        userClient, notificationClient, modelMapper);

        assertThat(service.getPublicProjects())
                .hasSize(1)
                .extracting(CreateProjectResponseDto::getName)
                .containsExactly("Active");
    }

    @Test
    void forkProjectCreatesCopyAndIncrementsOriginalForkCount() {
        SecurityContextHolder.getContext().setAuthentication(developerAuth("forker"));
        when(userClient.getUserIdByUsername("forker")).thenReturn(77L);
        Project original = new Project();
        original.setProjectId(5);
        original.setName("Base");
        original.setDescription("Original project");
        original.setLanguage("Java");
        original.setVisibility("PUBLIC");
        original.setIsArchived(false);
        original.setForkCount(2);
        when(projectRepository.findById(5)).thenReturn(Optional.of(original));
        when(projectRepository.save(any(Project.class))).thenAnswer(invocation -> invocation.getArgument(0));
        ProjectServiceImplementation service =
                new ProjectServiceImplementation(projectRepository, projectMemberRepository, projectInviteRepository,
                        userClient, notificationClient, modelMapper);

        CreateProjectResponseDto response = service.forkProject(5, 77L);

        assertThat(response.getName()).isEqualTo("Base (Fork)");
        assertThat(original.getForkCount()).isEqualTo(3);
        verify(projectRepository).save(original);
    }

    @Test
    void inviteMemberCreatesPendingInviteForResolvedUsername() {
        SecurityContextHolder.getContext().setAuthentication(
                developerAuth("owner"));
        Project project = new Project();
        project.setProjectId(11);
        project.setOwnerId(1);
        project.setName("Shared Workspace");
        when(projectRepository.findById(11)).thenReturn(Optional.of(project));
        when(userClient.getUserIdByUsername("owner")).thenReturn(1L);
        when(userClient.getUserIdByUsername("new-dev")).thenReturn(7L);
        when(projectMemberRepository.existsByProjectIdAndUserId(11, 7)).thenReturn(false);
        when(projectInviteRepository.findByProjectIdAndRecipientUserIdAndStatus(11, 7, "PENDING"))
                .thenReturn(Optional.empty());
        when(projectInviteRepository.save(any(ProjectInvite.class))).thenAnswer(invocation -> {
            ProjectInvite invite = invocation.getArgument(0);
            invite.setInviteId(20L);
            return invite;
        });
        ProjectServiceImplementation service =
                new ProjectServiceImplementation(projectRepository, projectMemberRepository, projectInviteRepository,
                        userClient, notificationClient, modelMapper);
        InviteMemberRequestDto request = new InviteMemberRequestDto();
        request.setUsername("new-dev");
        request.setRole("editor");

        var response = service.inviteMember(11, request);

        assertThat(response.getInviteId()).isEqualTo(20L);
        assertThat(response.getStatus()).isEqualTo("PENDING");
        assertThat(response.getRole()).isEqualTo("EDITOR");
    }

    @Test
    void acceptInviteAddsMemberAndMarksInviteAccepted() {
        SecurityContextHolder.getContext().setAuthentication(
                developerAuth("invitee"));
        ProjectInvite invite = new ProjectInvite();
        invite.setInviteId(33L);
        invite.setProjectId(9);
        invite.setRecipientUserId(44);
        invite.setRecipientUserName("invitee");
        invite.setRole("VIEWER");
        invite.setStatus("PENDING");
        when(userClient.getUserIdByUsername("invitee")).thenReturn(44L);
        when(projectInviteRepository.findById(33L)).thenReturn(Optional.of(invite));
        when(projectMemberRepository.existsByProjectIdAndUserId(9, 44)).thenReturn(false);
        when(projectInviteRepository.save(any(ProjectInvite.class))).thenAnswer(invocation -> invocation.getArgument(0));
        ProjectServiceImplementation service =
                new ProjectServiceImplementation(projectRepository, projectMemberRepository, projectInviteRepository,
                        userClient, notificationClient, modelMapper);

        var response = service.acceptInvite(33L);

        assertThat(response.getStatus()).isEqualTo("ACCEPTED");
        verify(projectMemberRepository).save(any(ProjectMember.class));
    }

    @Test
    void getProjectsByMemberCombinesOwnedAndJoinedProjectsWithoutDuplicates() {
        SecurityContextHolder.getContext().setAuthentication(developerAuth("member"));
        when(userClient.getUserIdByUsername("member")).thenReturn(9L);
        Project owned = new Project();
        owned.setProjectId(1);
        owned.setOwnerId(9);
        owned.setName("Owned");
        owned.setIsArchived(false);
        Project joined = new Project();
        joined.setProjectId(2);
        joined.setOwnerId(5);
        joined.setName("Joined");
        joined.setIsArchived(false);
        ProjectMember member = new ProjectMember();
        member.setProjectId(2);
        member.setUserId(9);
        when(projectRepository.findByOwnerId(9)).thenReturn(List.of(owned));
        when(projectMemberRepository.findByUserId(9)).thenReturn(List.of(member));
        when(projectRepository.findById(1)).thenReturn(Optional.of(owned));
        when(projectRepository.findById(2)).thenReturn(Optional.of(joined));
        ProjectServiceImplementation service =
                new ProjectServiceImplementation(projectRepository, projectMemberRepository, projectInviteRepository,
                        userClient, notificationClient, modelMapper);

        assertThat(service.getProjectsByMember(9))
                .extracting(CreateProjectResponseDto::getName)
                .containsExactly("Owned", "Joined");
    }

    private UsernamePasswordAuthenticationToken developerAuth(String username) {
        return new UsernamePasswordAuthenticationToken(
                username,
                "Bearer token",
                List.of(new SimpleGrantedAuthority("ROLE_DEVELOPER")));
    }
}
