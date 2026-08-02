package com.executionservice.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "user_credit_wallets", uniqueConstraints = {
        @UniqueConstraint(name = "uk_wallet_user_id", columnNames = "user_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserCreditWallet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, unique = true)
    private Integer userId;

    @Column(nullable = false)
    @Builder.Default
    private Integer credits = 0;

    @Column(name = "runs_remaining", nullable = false)
    @Builder.Default
    private Integer runsRemaining = 0;

    @Column(name = "total_runs_purchased", nullable = false)
    @Builder.Default
    private Integer totalRunsPurchased = 0;

    @Column(name = "total_runs_used", nullable = false)
    @Builder.Default
    private Integer totalRunsUsed = 0;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        updatedAt = LocalDateTime.now();
        if (credits == null) credits = 0;
        if (runsRemaining == null) runsRemaining = 0;
        if (totalRunsPurchased == null) totalRunsPurchased = 0;
        if (totalRunsUsed == null) totalRunsUsed = 0;
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
