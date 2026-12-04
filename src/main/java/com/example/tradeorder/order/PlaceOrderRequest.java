package com.example.tradeorder.order;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.DecimalMax;
import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;

public record PlaceOrderRequest(
        @NotBlank @Size(max = 16) String symbol,
        @NotNull Side side,
        @NotNull @Positive @Digits(integer = 15, fraction = 4)
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal price,
        @NotNull @Positive @Digits(integer = 19, fraction = 0) @JsonFormat(shape = JsonFormat.Shape.STRING)
        @DecimalMax("9223372036854775807") BigDecimal quantity) {
}
