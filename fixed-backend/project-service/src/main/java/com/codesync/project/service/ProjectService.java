package com.codesync.project.service;

import java.util.List;

import com.codesync.project.dto.CreateProjectDto;
import com.codesync.project.dto.CreateProjectResponseDto;
import com.codesync.project.dto.InviteMemberRequestDto;
import com.codesync.project.dto.ProjectInviteResponseDto;
import com.codesync.project.dto.ProjectMemberResponseDto;


public interface ProjectService {

    CreateProjectResponseDto createProject(CreateProjectDto dto);

    CreateProjectResponseDto getProjectById(Integer id);

    CreateProjectResponseDto getPublicProjectById(Integer id);

    List<CreateProjectResponseDto> getProjectsByOwner(Integer ownerId);

    List<CreateProjectResponseDto> getPublicProjects();

    List<CreateProjectResponseDto> searchPublicProjects(String keyword);

    List<CreateProjectResponseDto> searchProjects(String keyword);

    CreateProjectResponseDto updateProject(Integer id, CreateProjectDto dto);

    void archiveProject(Integer id);

    void deleteProject(Integer id);

    CreateProjectResponseDto forkProject(Integer id, Long newOwnerId);

    void starProject(Integer id);

    List<CreateProjectResponseDto> getProjectsByLanguage(String language);

    ProjectInviteResponseDto inviteMember(Integer projectId, InviteMemberRequestDto requestDto);

    ProjectInviteResponseDto acceptInvite(Long inviteId);

    ProjectInviteResponseDto declineInvite(Long inviteId);

    List<ProjectMemberResponseDto> getProjectMembers(Integer projectId);

    List<CreateProjectResponseDto> getProjectsByMember(Integer userId);

    void removeMember(Integer projectId, Integer userId);


}
