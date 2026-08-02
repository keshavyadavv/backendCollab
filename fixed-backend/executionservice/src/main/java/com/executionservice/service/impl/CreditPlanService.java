package com.executionservice.service.impl;

import com.executionservice.dto.CreditPlanDto;
import com.executionservice.entity.CreditPlan;
import com.executionservice.exception.ResourceNotFoundException;
import com.executionservice.repository.CreditPlanRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CreditPlanService {

    private final CreditPlanRepository planRepository;

    @PostConstruct
    @Transactional
    public void seedPlansIfMissing() {
        if (!planRepository.findByActiveTrueOrderByDisplayOrderAsc().isEmpty()) {
            return;
        }

        planRepository.saveAll(List.of(
                CreditPlan.builder()
                        .planCode("STARTER_100")
                        .name("Starter 100")
                        .description("₹100 for 100 runs")
                        .amountPaise(10_000)
                        .runsIncluded(100)
                        .displayOrder(1)
                        .active(true)
                        .build(),
                CreditPlan.builder()
                        .planCode("PRO_250")
                        .name("Pro 250")
                        .description("₹200 for 250 runs")
                        .amountPaise(20_000)
                        .runsIncluded(250)
                        .displayOrder(2)
                        .active(true)
                        .build(),
                CreditPlan.builder()
                        .planCode("SCALE_700")
                        .name("Scale 700")
                        .description("₹500 for 700 runs")
                        .amountPaise(50_000)
                        .runsIncluded(700)
                        .displayOrder(3)
                        .active(true)
                        .build()
        ));
    }

    @Transactional(readOnly = true)
    public List<CreditPlanDto> getActivePlans() {
        return planRepository.findByActiveTrueOrderByDisplayOrderAsc().stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public CreditPlan getActivePlanByCode(String planCode) {
        return planRepository.findByPlanCodeAndActiveTrue(planCode)
                .orElseThrow(() -> new ResourceNotFoundException("Plan not found: " + planCode));
    }

    public CreditPlanDto toDto(CreditPlan plan) {
        return CreditPlanDto.builder()
                .planCode(plan.getPlanCode())
                .name(plan.getName())
                .description(plan.getDescription())
                .amountPaise(plan.getAmountPaise())
                .amountRupees(plan.getAmountPaise() / 100)
                .runsIncluded(plan.getRunsIncluded())
                .build();
    }
}
