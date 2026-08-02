package com.executionservice.repository;

import com.executionservice.entity.CreditPlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CreditPlanRepository extends JpaRepository<CreditPlan, Long> {

    List<CreditPlan> findByActiveTrueOrderByDisplayOrderAsc();

    Optional<CreditPlan> findByPlanCodeAndActiveTrue(String planCode);
}
