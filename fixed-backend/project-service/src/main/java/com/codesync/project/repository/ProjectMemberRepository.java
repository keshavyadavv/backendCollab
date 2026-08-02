package com.codesync.project.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.codesync.project.entity.ProjectMember;

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, Long> {

    List<ProjectMember> findByProjectId(Integer projectId);

    List<ProjectMember> findByUserId(Integer userId);

    Optional<ProjectMember> findByProjectIdAndUserId(Integer projectId, Integer userId);

    boolean existsByProjectIdAndUserId(Integer projectId, Integer userId);

    void deleteByProjectIdAndUserId(Integer projectId, Integer userId);
}
