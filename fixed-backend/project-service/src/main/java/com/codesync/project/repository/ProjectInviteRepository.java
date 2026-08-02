package com.codesync.project.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.codesync.project.entity.ProjectInvite;

public interface ProjectInviteRepository extends JpaRepository<ProjectInvite, Long> {

    List<ProjectInvite> findByProjectId(Integer projectId);

    List<ProjectInvite> findByRecipientUserIdAndStatus(Integer recipientUserId, String status);

    Optional<ProjectInvite> findByProjectIdAndRecipientUserIdAndStatus(Integer projectId, Integer recipientUserId, String status);
}
