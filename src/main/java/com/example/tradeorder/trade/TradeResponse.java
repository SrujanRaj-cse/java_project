package com.example.tradeorder.trade;

import java.math.BigDecimal;
import java.time.Instant;
import com.fasterxml.jackson.annotation.JsonFormat;

public record TradeResponse(Long id, String symbol, Long buyOrderId, Long sellOrderId,
                            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal price,
                            @JsonFormat(shape = JsonFormat.Shape.STRING) long quantity, Instant executedAt) {
}
