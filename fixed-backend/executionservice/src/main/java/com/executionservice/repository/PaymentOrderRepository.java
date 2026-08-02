package com.executionservice.repository;

import com.executionservice.entity.PaymentOrder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentOrderRepository extends JpaRepository<PaymentOrder, Long> {

    Optional<PaymentOrder> findByRazorpayOrderId(String razorpayOrderId);

    Optional<PaymentOrder> findByRazorpayOrderIdAndUserId(String razorpayOrderId, Integer userId);

    boolean existsByRazorpayPaymentId(String razorpayPaymentId);

    List<PaymentOrder> findByUserId(Integer userId);
}
