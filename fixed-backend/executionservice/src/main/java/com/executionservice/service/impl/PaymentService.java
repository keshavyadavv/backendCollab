package com.executionservice.service.impl;

import com.executionservice.dto.CreatePaymentOrderRequestDto;
import com.executionservice.dto.CreatePaymentOrderResponseDto;
import com.executionservice.dto.UserCreditsDto;
import com.executionservice.dto.VerifyPaymentRequestDto;
import com.executionservice.dto.VerifyPaymentResponseDto;
import com.executionservice.entity.CreditPlan;
import com.executionservice.entity.PaymentOrder;
import com.executionservice.entity.UserCreditWallet;
import com.executionservice.exception.ResourceNotFoundException;
import com.executionservice.repository.PaymentOrderRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {

    private static final String STATUS_CREATED = "CREATED";
    private static final String STATUS_PAID = "PAID";
    private static final String STATUS_FAILED = "FAILED";

    private final PaymentOrderRepository paymentOrderRepository;
    private final CreditPlanService creditPlanService;
    private final UserCreditWalletService walletService;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(12))
            .build();

    @Value("${razorpay.key-id:}")
    private String razorpayKeyId;

    @Value("${razorpay.key-secret:}")
    private String razorpayKeySecret;

    @Value("${razorpay.base-url:https://api.razorpay.com}")
    private String razorpayBaseUrl;

    @Value("${razorpay.currency:INR}")
    private String razorpayCurrency;

    @Transactional
    public CreatePaymentOrderResponseDto createOrder(CreatePaymentOrderRequestDto request) {
        ensureRazorpayConfigured();

        CreditPlan plan = creditPlanService.getActivePlanByCode(request.getPlanCode());
        walletService.getOrCreateWallet(request.getUserId());

        Map<String, Object> payload = new HashMap<>();
        payload.put("amount", plan.getAmountPaise());
        payload.put("currency", razorpayCurrency);
        payload.put("receipt", buildReceipt(request.getUserId(), plan.getPlanCode()));
        payload.put("notes", Map.of(
                "userId", String.valueOf(request.getUserId()),
                "planCode", plan.getPlanCode()
        ));

        JsonNode orderNode = postToRazorpay("/v1/orders", payload);
        String razorpayOrderId = requireText(orderNode, "id");
        int amount = orderNode.path("amount").asInt(plan.getAmountPaise());
        String currency = orderNode.path("currency").asText(razorpayCurrency);

        PaymentOrder localOrder = PaymentOrder.builder()
                .orderRef("local_" + UUID.randomUUID())
                .userId(request.getUserId())
                .planCode(plan.getPlanCode())
                .amountPaise(amount)
                .currency(currency)
                .runsToCredit(plan.getRunsIncluded())
                .razorpayOrderId(razorpayOrderId)
                .status(STATUS_CREATED)
                .build();
        paymentOrderRepository.saveAndFlush(localOrder);

        return CreatePaymentOrderResponseDto.builder()
                .keyId(razorpayKeyId)
                .orderId(razorpayOrderId)
                .amount(amount)
                .currency(currency)
                .planCode(plan.getPlanCode())
                .runsIncluded(plan.getRunsIncluded())
                .amountRupees(amount / 100)
                .build();
    }

    @Transactional
    public VerifyPaymentResponseDto verifyPayment(VerifyPaymentRequestDto request) {
        ensureRazorpayConfigured();

        PaymentOrder order = paymentOrderRepository
                .findByRazorpayOrderIdAndUserId(request.getRazorpayOrderId(), request.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Payment order not found for user"));

        if (STATUS_PAID.equalsIgnoreCase(order.getStatus())) {
            UserCreditsDto credits = walletService.getCredits(order.getUserId());
            return VerifyPaymentResponseDto.builder()
                    .status(STATUS_PAID)
                    .paymentId(order.getRazorpayPaymentId())
                    .orderId(order.getRazorpayOrderId())
                    .creditedRuns(order.getRunsToCredit())
                    .wallet(credits)
                    .build();
        }

        if (paymentOrderRepository.existsByRazorpayPaymentId(request.getRazorpayPaymentId())
                && (order.getRazorpayPaymentId() == null || !request.getRazorpayPaymentId().equals(order.getRazorpayPaymentId()))) {
            throw new IllegalArgumentException("Payment id already linked to another order.");
        }

        if (!isValidSignature(request.getRazorpayOrderId(), request.getRazorpayPaymentId(), request.getRazorpaySignature())) {
            markFailedAttempt(order, "Invalid Razorpay signature");
            throw new IllegalArgumentException("Invalid payment signature.");
        }

        JsonNode paymentNode = getFromRazorpay("/v1/payments/" + request.getRazorpayPaymentId());
        String linkedOrderId = paymentNode.path("order_id").asText("");
        String paymentStatus = paymentNode.path("status").asText("");

        if (!request.getRazorpayOrderId().equals(linkedOrderId)) {
            markFailedAttempt(order, "Payment does not belong to order");
            throw new IllegalArgumentException("Payment/order mismatch.");
        }
        if (!"captured".equalsIgnoreCase(paymentStatus) && !"authorized".equalsIgnoreCase(paymentStatus)) {
            markFailedAttempt(order, "Payment is not captured/authorized: " + paymentStatus);
            throw new IllegalArgumentException("Payment is not successful.");
        }

        order.setVerificationAttempts(order.getVerificationAttempts() + 1);
        order.setRazorpayPaymentId(request.getRazorpayPaymentId());
        order.setRazorpaySignature(request.getRazorpaySignature());
        order.setStatus(STATUS_PAID);
        order.setLastError(null);
        order.setVerifiedAt(LocalDateTime.now());

        UserCreditWallet wallet = walletService.addRuns(order.getUserId(), order.getRunsToCredit());
        paymentOrderRepository.saveAndFlush(order);

        return VerifyPaymentResponseDto.builder()
                .status(STATUS_PAID)
                .paymentId(order.getRazorpayPaymentId())
                .orderId(order.getRazorpayOrderId())
                .creditedRuns(order.getRunsToCredit())
                .wallet(walletService.toDto(wallet))
                .build();
    }

    private void markFailedAttempt(PaymentOrder order, String error) {
        order.setStatus(STATUS_FAILED);
        order.setVerificationAttempts(order.getVerificationAttempts() + 1);
        order.setLastError(error);
        paymentOrderRepository.saveAndFlush(order);
    }

    private String buildReceipt(Integer userId, String planCode) {
        return "cs_" + userId + "_" + planCode + "_" + System.currentTimeMillis();
    }

    private boolean isValidSignature(String orderId, String paymentId, String signature) {
        try {
            String payload = orderId + "|" + paymentId;
            Mac hmac = Mac.getInstance("HmacSHA256");
            hmac.init(new SecretKeySpec(razorpayKeySecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = hmac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            String expected = bytesToHex(digest);
            return expected.equals(signature);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to verify payment signature", ex);
        }
    }

    private JsonNode postToRazorpay(String path, Object payload) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(razorpayBaseUrl + path))
                    .header("Authorization", basicAuthHeader())
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(20))
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("Razorpay order API failed: " + response.statusCode() + " " + response.body());
            }
            return objectMapper.readTree(response.body());
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to create Razorpay order", ex);
        }
    }

    private JsonNode getFromRazorpay(String path) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(razorpayBaseUrl + path))
                    .header("Authorization", basicAuthHeader())
                    .header("Accept", "application/json")
                    .timeout(Duration.ofSeconds(20))
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("Razorpay payment fetch failed: " + response.statusCode() + " " + response.body());
            }
            return objectMapper.readTree(response.body());
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to fetch Razorpay payment details", ex);
        }
    }

    private String basicAuthHeader() {
        String token = razorpayKeyId + ":" + razorpayKeySecret;
        return "Basic " + Base64.getEncoder().encodeToString(token.getBytes(StandardCharsets.UTF_8));
    }

    private void ensureRazorpayConfigured() {
        if (razorpayKeyId == null || razorpayKeyId.isBlank() || razorpayKeySecret == null || razorpayKeySecret.isBlank()) {
            throw new IllegalStateException("Razorpay is not configured. Set RAZORPAY_KEY_ID and RAZORPAY_KEY_SECRET.");
        }
    }

    private String requireText(JsonNode node, String field) {
        String value = node.path(field).asText("");
        if (value.isBlank()) {
            throw new IllegalStateException("Razorpay response missing field: " + field);
        }
        return value;
    }

    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
