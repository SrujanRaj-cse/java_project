package com.example.tradeorder.stock;

import java.math.BigDecimal;

public record StockResponse(Long id, String symbol, String name, String exchange,
                            BigDecimal lastTradedPrice, boolean active) {
}
