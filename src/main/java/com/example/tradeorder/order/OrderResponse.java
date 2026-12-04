package com.example.tradeorder.order;

import java.math.BigDecimal;
import java.time.Instant;
import com.fasterxml.jackson.annotation.JsonFormat;

public record OrderResponse(Long id, Long accountId, String symbol, Side side,
                            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal price,
                            @JsonFormat(shape = JsonFormat.Shape.STRING) long quantity,
                            @JsonFormat(shape = JsonFormat.Shape.STRING) long filledQuantity, OrderStatus status,
                            String idempotencyKey, Instant createdAt, Instant updatedAt) {
}
