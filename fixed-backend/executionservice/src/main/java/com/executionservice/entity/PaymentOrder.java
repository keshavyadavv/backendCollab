package com.executionservice.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "payment_orders", indexes = {
        @Index(name = "idx_payment_orders_user_id", columnList = "user_id"),
        @Index(name = "idx_payment_orders_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_ref", nullable = false, unique = true, length = 80)
    private String orderRef;

    @Column(name = "user_id", nullable = false)
    private Integer userId;

    @Column(name = "plan_code", nullable = false, length = 64)
    private String planCode;

    @Column(name = "amount_paise", nullable = false)
    private Integer amountPaise;

    @Column(nullable = false, length = 8)
    private String currency;

    @Column(name = "runs_to_credit", nullable = false)
    private Integer runsToCredit;

    @Column(name = "razorpay_order_id", nullable = false, unique = true, length = 120)
    private String razorpayOrderId;

    @Column(name = "razorpay_payment_id", unique = true, length = 120)
    private String razorpayPaymentId;

    @Column(name = "razorpay_signature", columnDefinition = "TEXT")
    private String razorpaySignature;

    @Column(nullable = false, length = 30)
    private String status;

    @Column(name = "verification_attempts", nullable = false)
    @Builder.Default
    private Integer verificationAttempts = 0;

    @Column(name = "last_error", columnDefinition = "TEXT")
    private String lastError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (verificationAttempts == null) verificationAttempts = 0;
    }
}
