package com.executionservice.service.impl;

import com.executionservice.dto.ExecutionAnalyticsDto;
import com.executionservice.dto.ExecutionPlatformAnalyticsDto;
import com.executionservice.dto.MetricPointDto;
import com.executionservice.entity.ExecutionJob;
import com.executionservice.entity.PaymentOrder;
import com.executionservice.repository.ExecutionRepository;
import com.executionservice.repository.PaymentOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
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
public class ExecutionAnalyticsService {

    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("MMM yyyy");

    private final ExecutionRepository executionRepository;
    private final PaymentOrderRepository paymentOrderRepository;

    public ExecutionAnalyticsDto getUserAnalytics(Integer userId) {
        List<ExecutionJob> jobs = executionRepository.findByUserId(userId);
        List<PaymentOrder> payments = paymentOrderRepository.findByUserId(userId);

        long successfulRuns = jobs.stream().filter(job -> "SUCCESS".equalsIgnoreCase(job.getStatus())).count();
        long failedRuns = jobs.stream().filter(job -> !"SUCCESS".equalsIgnoreCase(job.getStatus())).count();
        long completedPayments = payments.stream().filter(payment -> "PAID".equalsIgnoreCase(payment.getStatus())).count();
        long runsPurchased = payments.stream()
                .filter(payment -> "PAID".equalsIgnoreCase(payment.getStatus()))
                .map(PaymentOrder::getRunsToCredit)
                .filter(java.util.Objects::nonNull)
                .mapToLong(Integer::longValue)
                .sum();
        BigDecimal totalSpent = payments.stream()
                .filter(payment -> "PAID".equalsIgnoreCase(payment.getStatus()))
                .map(PaymentOrder::getAmountPaise)
                .filter(java.util.Objects::nonNull)
                .map(amount -> BigDecimal.valueOf(amount).movePointLeft(2))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return ExecutionAnalyticsDto.builder()
                .userId(userId)
                .totalRuns(jobs.size())
                .successfulRuns(successfulRuns)
                .failedRuns(failedRuns)
                .paymentsCompleted(completedPayments)
                .totalRunsPurchased(runsPurchased)
                .totalSpent(totalSpent)
                .contributionScore(jobs.size() + successfulRuns + runsPurchased)
                .activity(buildActivity(jobs, payments))
                .build();
    }

    public ExecutionPlatformAnalyticsDto getPlatformAnalytics() {
        List<ExecutionJob> jobs = executionRepository.findAll();
        List<PaymentOrder> payments = paymentOrderRepository.findAll();

        long successfulRuns = jobs.stream().filter(job -> "SUCCESS".equalsIgnoreCase(job.getStatus())).count();
        long failedRuns = jobs.stream().filter(job -> !"SUCCESS".equalsIgnoreCase(job.getStatus())).count();
        long completedPayments = payments.stream().filter(payment -> "PAID".equalsIgnoreCase(payment.getStatus())).count();
        long runsPurchased = payments.stream()
                .filter(payment -> "PAID".equalsIgnoreCase(payment.getStatus()))
                .map(PaymentOrder::getRunsToCredit)
                .filter(java.util.Objects::nonNull)
                .mapToLong(Integer::longValue)
                .sum();
        BigDecimal totalRevenue = payments.stream()
                .filter(payment -> "PAID".equalsIgnoreCase(payment.getStatus()))
                .map(PaymentOrder::getAmountPaise)
                .filter(java.util.Objects::nonNull)
                .map(amount -> BigDecimal.valueOf(amount).movePointLeft(2))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return ExecutionPlatformAnalyticsDto.builder()
                .totalRuns(jobs.size())
                .successfulRuns(successfulRuns)
                .failedRuns(failedRuns)
                .paymentsCompleted(completedPayments)
                .totalRunsPurchased(runsPurchased)
                .totalRevenue(totalRevenue)
                .activity(buildActivity(jobs, payments))
                .build();
    }

    private List<MetricPointDto> buildActivity(List<ExecutionJob> jobs, List<PaymentOrder> payments) {
        Map<YearMonth, Long> counts = new TreeMap<>();
        jobs.stream()
                .map(ExecutionJob::getCreatedAt)
                .filter(java.util.Objects::nonNull)
                .forEach(createdAt -> counts.merge(YearMonth.from(createdAt), 1L, Long::sum));
        payments.stream()
                .map(PaymentOrder::getCreatedAt)
                .filter(java.util.Objects::nonNull)
                .forEach(createdAt -> counts.merge(YearMonth.from(createdAt), 1L, Long::sum));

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
