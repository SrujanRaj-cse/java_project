package com.example.tradeorder.trade;

import java.math.BigDecimal;
import java.time.Instant;

public record TradeResponse(Long id, String symbol, Long buyOrderId, Long sellOrderId,
                            BigDecimal price, long quantity, Instant executedAt) {
}
