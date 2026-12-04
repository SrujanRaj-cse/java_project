package com.example.tradeorder.order;

import java.math.BigDecimal;
import java.time.Instant;

public record OrderResponse(Long id, Long accountId, String symbol, Side side, BigDecimal price,
                            long quantity, long filledQuantity, OrderStatus status,
                            String idempotencyKey, Instant createdAt, Instant updatedAt) {
}
