package com.executionservice.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DeductRunRequestDto {

    @NotNull(message = "User id is required")
    private Integer userId;

    @Min(value = 1, message = "Runs must be at least 1")
    private Integer runs = 1;
}
