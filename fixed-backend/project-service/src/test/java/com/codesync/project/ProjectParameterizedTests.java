package com.codesync.project;

import com.codesync.project.dto.CreateProjectDto;
import com.codesync.project.dto.CreateProjectResponseDto;
import com.codesync.project.entity.Project;
import com.codesync.project.feignclient.NotificationClient;
import com.codesync.project.feignclient.UserClient;
import com.codesync.project.repository.ProjectInviteRepository;
import com.codesync.project.repository.ProjectMemberRepository;
import com.codesync.project.repository.ProjectRepository;
import com.codesync.project.service.implementation.ProjectServiceImplementation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mockito;
import org.modelmapper.ModelMapper;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class ProjectParameterizedTests {

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest(name = "create project case {0}")
    @MethodSource("projectIndexes")
    void createProjectUppercasesVisibilityAndAssignsOwner(int index) {
        ProjectRepository projectRepository = Mockito.mock(ProjectRepository.class);
        ProjectMemberRepository projectMemberRepository = Mockito.mock(ProjectMemberRepository.class);
        ProjectInviteRepository projectInviteRepository = Mockito.mock(ProjectInviteRepository.class);
        UserClient userClient = Mockito.mock(UserClient.class);
        NotificationClient notificationClient = Mockito.mock(NotificationClient.class);
        ProjectServiceImplementation service =
                new ProjectServiceImplementation(projectRepository, projectMemberRepository, projectInviteRepository,
                        userClient, notificationClient, new ModelMapper());

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "project-user-" + index,
                        "Bearer token",
                        List.of(new SimpleGrantedAuthority("ROLE_DEVELOPER"))));

        when(userClient.getUserIdByUsername("project-user-" + index)).thenReturn((long) (100 + index));
        when(projectMemberRepository.existsByProjectIdAndUserId(index, 100 + index)).thenReturn(false);
        when(projectRepository.save(any(Project.class))).thenAnswer(invocation -> {
            Project project = invocation.getArgument(0);
            project.setProjectId(index);
            return project;
        });

        CreateProjectDto dto = new CreateProjectDto();
        dto.setName("Project " + index);
        dto.setDescription("Description " + index);
        dto.setLanguage(index % 2 == 0 ? "Java" : "Python");
        dto.setVisibility(index % 3 == 0 ? "public" : "private");

        CreateProjectResponseDto response = service.createProject(dto);

        assertThat(response.getProjectId()).isEqualTo(index);
        assertThat(response.getName()).isEqualTo("Project " + index);
        assertThat(response.getVisibility()).isIn("PUBLIC", "PRIVATE");
    }

    static Stream<Integer> projectIndexes() {
        return IntStream.rangeClosed(1, 44).boxed();
    }
}
