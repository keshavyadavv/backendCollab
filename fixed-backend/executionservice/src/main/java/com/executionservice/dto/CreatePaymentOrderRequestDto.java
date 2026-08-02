package com.executionservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreatePaymentOrderRequestDto {

    @NotNull(message = "User id is required")
    private Integer userId;

    @NotBlank(message = "Plan code is required")
    private String planCode;
}
