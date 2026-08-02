package com.executionservice.controller;

import com.executionservice.dto.*;
import com.executionservice.entity.UserCreditWallet;
import com.executionservice.exception.ExecutionAccessDeniedException;
import com.executionservice.service.impl.CreditPlanService;
import com.executionservice.service.impl.PaymentService;
import com.executionservice.service.impl.UserCreditWalletService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/executions")
@RequiredArgsConstructor
public class BillingController {

    private final CreditPlanService creditPlanService;
    private final UserCreditWalletService walletService;
    private final PaymentService paymentService;

    @GetMapping("/plans")
    public ResponseEntity<ApiResponse<List<CreditPlanDto>>> getPlans(
            @RequestHeader(value = "X-Role", required = false) String role) {
        requireDeveloper(role);
        return ResponseEntity.ok(ApiResponse.success("Plans fetched successfully", creditPlanService.getActivePlans()));
    }

    @GetMapping("/credits/{userId}")
    public ResponseEntity<ApiResponse<UserCreditsDto>> getCredits(
            @PathVariable Integer userId,
            @RequestHeader(value = "X-Role", required = false) String role,
            @RequestHeader(value = "X-User-Id", required = false) String authenticatedUserId) {
        requireDeveloper(role);
        validateUserIdentity(userId, authenticatedUserId);
        return ResponseEntity.ok(ApiResponse.success("Credits fetched successfully", walletService.getCredits(userId)));
    }

    @PostMapping("/credits/deduct")
    public ResponseEntity<ApiResponse<UserCreditsDto>> deductRun(
            @Valid @RequestBody DeductRunRequestDto request,
            @RequestHeader(value = "X-Role", required = false) String role,
            @RequestHeader(value = "X-User-Id", required = false) String authenticatedUserId) {
        requireDeveloper(role);
        validateUserIdentity(request.getUserId(), authenticatedUserId);
        UserCreditWallet wallet = walletService.consumeRuns(request.getUserId(), request.getRuns());
        return ResponseEntity.ok(ApiResponse.success("Run deducted successfully", walletService.toDto(wallet)));
    }

    @PostMapping("/payments/order")
    public ResponseEntity<ApiResponse<CreatePaymentOrderResponseDto>> createOrder(
            @Valid @RequestBody CreatePaymentOrderRequestDto request,
            @RequestHeader(value = "X-Role", required = false) String role,
            @RequestHeader(value = "X-User-Id", required = false) String authenticatedUserId) {
        requireDeveloper(role);
        validateUserIdentity(request.getUserId(), authenticatedUserId);
        CreatePaymentOrderResponseDto response = paymentService.createOrder(request);
        return ResponseEntity.ok(ApiResponse.success("Order created successfully", response));
    }

    @PostMapping("/payments/verify")
    public ResponseEntity<ApiResponse<VerifyPaymentResponseDto>> verifyPayment(
            @Valid @RequestBody VerifyPaymentRequestDto request,
            @RequestHeader(value = "X-Role", required = false) String role,
            @RequestHeader(value = "X-User-Id", required = false) String authenticatedUserId) {
        requireDeveloper(role);
        validateUserIdentity(request.getUserId(), authenticatedUserId);
        VerifyPaymentResponseDto response = paymentService.verifyPayment(request);
        return ResponseEntity.ok(ApiResponse.success("Payment verified successfully", response));
    }

    private void requireDeveloper(String role) {
        if (role == null || !("DEVELOPER".equalsIgnoreCase(role)
                || "ADMIN".equalsIgnoreCase(role)
                || "SUPER_ADMIN".equalsIgnoreCase(role))) {
            throw new ExecutionAccessDeniedException("Only developers or admins can access billing APIs.");
        }
    }

    private void validateUserIdentity(Integer requestedUserId, String authenticatedUserId) {
        if (authenticatedUserId == null || authenticatedUserId.isBlank()) return;
        try {
            int parsed = Integer.parseInt(authenticatedUserId);
            if (!requestedUserId.equals(parsed)) {
                throw new ExecutionAccessDeniedException("User mismatch detected for billing request.");
            }
        } catch (NumberFormatException ignored) {
            // If claim header is malformed, keep backward compatibility for now.
        }
    }
}
