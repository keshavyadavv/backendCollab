package com.executionservice.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class VerifyPaymentRequestDto {

    @NotNull(message = "User id is required")
    private Integer userId;

    @NotBlank(message = "Order id is required")
    @JsonAlias({"orderId"})
    private String razorpayOrderId;

    @NotBlank(message = "Payment id is required")
    @JsonAlias({"paymentId"})
    private String razorpayPaymentId;

    @NotBlank(message = "Signature is required")
    @JsonAlias({"signature"})
    private String razorpaySignature;
}
