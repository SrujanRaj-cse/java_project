package com.example.tradeorder.account;

import java.math.BigDecimal;
import java.time.Instant;
import com.fasterxml.jackson.annotation.JsonFormat;

public record AccountResponse(Long id, Long userId,
                              @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal balance,
                              @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal reserved,
                              @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal available,
                              String currency, Instant createdAt) {
}
