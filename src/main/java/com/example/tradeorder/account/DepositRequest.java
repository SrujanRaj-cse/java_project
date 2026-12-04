package com.example.tradeorder.account;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonFormat;

public record DepositRequest(
        @NotNull @Positive @Digits(integer = 15, fraction = 4)
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount) {
}
