package com.example.tradeorder.stock;

import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonFormat;

public record StockResponse(Long id, String symbol, String name, String exchange,
                            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal lastTradedPrice, boolean active) {
}
