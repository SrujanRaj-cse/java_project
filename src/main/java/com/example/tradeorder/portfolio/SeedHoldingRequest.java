package com.example.tradeorder.portfolio;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonFormat;

public record SeedHoldingRequest(
        @NotBlank @Size(max = 16) String symbol,
        @Positive @JsonFormat(shape = JsonFormat.Shape.STRING) long quantity,
        @Positive @Digits(integer = 15, fraction = 4)
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal averageCost) {
}
