package com.example.tradeorder.account;

import java.math.BigDecimal;
import java.time.Instant;

public record AccountResponse(Long id, Long userId, BigDecimal balance, BigDecimal reserved,
                              BigDecimal available, String currency, Instant createdAt) {
}
