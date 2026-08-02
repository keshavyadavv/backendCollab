package com.codesync.auth.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.codesync.auth.entity.DeveloperApplicationReceived;

public interface DeveloperApplication extends JpaRepository<DeveloperApplicationReceived, Integer> {

	Optional<DeveloperApplicationReceived> findByEmail(String email);

	Optional<DeveloperApplicationReceived> findByEmailAndStatus(String email, String status);

	java.util.List<DeveloperApplicationReceived> findAllByStatusIgnoreCase(String status);
}
